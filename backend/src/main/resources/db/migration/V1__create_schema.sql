-- Midnight Munchies schema. Flyway runs this once, inside the "munchies" schema.
-- Money uses numeric, so prices and fees are never rounded by the database.

create table users (
    id            uuid primary key,
    username      text not null unique,
    password_hash text not null,
    role          text not null check (role in ('CUSTOMER', 'RESTAURANT_STAFF', 'COURIER', 'PLATFORM_OPERATOR')),
    created_at    timestamptz not null default now()
);

create table restaurants (
    id         uuid primary key,
    owner_id   uuid references users (id),
    name       text not null check (btrim(name) <> ''),
    status     text not null check (status in ('OPEN', 'PAUSED', 'CLOSED')),
    latitude   double precision not null check (latitude between -90 and 90),
    longitude  double precision not null check (longitude between -180 and 180),
    logo       text,
    menu_file  text,
    created_at timestamptz not null default now()
);
create unique index restaurants_name_unique on restaurants (lower(name));
create index restaurants_owner on restaurants (owner_id);

create table menu_items (
    id            uuid primary key,
    position      bigint generated always as identity,
    restaurant_id uuid not null references restaurants (id) on delete cascade,
    name          text not null check (btrim(name) <> ''),
    price         numeric not null check (price >= 0),
    status        text not null check (status in ('AVAILABLE', 'SOLD_OUT')),
    image         text,
    description   text[] not null default '{}'
);
create unique index menu_items_name_unique on menu_items (restaurant_id, lower(name));

create table orders (
    id               uuid primary key,
    customer_id      uuid not null references users (id),
    restaurant_id    uuid not null references restaurants (id),
    status           text not null check (status in ('PLACED', 'ACCEPTED', 'PREPARING', 'READY', 'PICKED_UP',
                                                     'DELIVERED', 'REJECTED', 'CANCELLED', 'REFUNDED')),
    created_at       timestamptz not null,
    accepted_at      timestamptz,
    rejection_reason text
);
create index orders_customer on orders (customer_id, created_at);
create index orders_restaurant on orders (restaurant_id, status, accepted_at);

-- Names and prices are copied when the order is placed. There is deliberately no reference to
-- menu_items, so editing or removing a dish never changes a past order.
create table order_lines (
    order_id       uuid not null references orders (id) on delete cascade,
    line_number    integer not null,
    menu_item_id   uuid not null,
    menu_item_name text,
    quantity       integer not null check (quantity >= 1),
    unit_price     numeric not null check (unit_price >= 0),
    primary key (order_id, line_number)
);

create table order_events (
    id            uuid primary key,
    position      bigint generated always as identity,
    order_id      uuid not null references orders (id) on delete cascade,
    restaurant_id uuid not null,
    from_status   text not null,
    to_status     text not null check (to_status <> from_status),
    occurred_at   timestamptz not null,
    actor_id      uuid not null,
    actor_role    text not null
);
create index order_events_order on order_events (order_id, position);

create table couriers (
    id                uuid primary key references users (id) on delete cascade,
    latitude          double precision not null,
    longitude         double precision not null,
    state             text not null check (state in ('OFFLINE', 'IDLE', 'ASSIGNED', 'CARRYING')),
    assigned_order_id uuid references orders (id),
    -- A courier holds an order exactly while assigned to it or carrying it.
    check ((state in ('ASSIGNED', 'CARRYING')) = (assigned_order_id is not null))
);

create table assignments (
    id           uuid primary key,
    order_id     uuid not null references orders (id) on delete cascade,
    courier_id   uuid not null references couriers (id) on delete cascade,
    status       text not null check (status in ('OFFERED', 'ACCEPTED', 'PICKED_UP', 'DELIVERED', 'REASSIGNED', 'DECLINED')),
    offered_at   timestamptz not null,
    accepted_at  timestamptz,
    picked_up_at timestamptz,
    delivered_at timestamptz,
    released_at  timestamptz,
    released_by  uuid
);
-- The database itself guarantees that two couriers never hold one order, and one courier never holds two.
create unique index assignments_one_active_per_order on assignments (order_id)
    where status in ('OFFERED', 'ACCEPTED', 'PICKED_UP');
create unique index assignments_one_active_per_courier on assignments (courier_id)
    where status in ('OFFERED', 'ACCEPTED', 'PICKED_UP');

create table dispatch_queue (
    order_id uuid primary key references orders (id) on delete cascade,
    position bigint generated always as identity
);

-- Billing record of each order. Its purchased items are the order's own order_lines.
create table ledger_entries (
    order_id              uuid primary key references orders (id) on delete cascade,
    courier_id            uuid references users (id),
    status                text not null,
    total_charge          numeric check (total_charge >= 0),
    item_subtotal         numeric,
    delivery_fee          numeric,
    service_fee           numeric,
    small_order_surcharge numeric,
    -- Either no breakdown is recorded, or a complete one that adds up to the total.
    check (num_nonnulls(item_subtotal, delivery_fee, service_fee, small_order_surcharge) in (0, 4)),
    check (item_subtotal is null
        or (total_charge is not null
            and item_subtotal + delivery_fee + service_fee + small_order_surcharge = total_charge))
);

create table ledger_timestamps (
    order_id    uuid not null references ledger_entries (order_id) on delete cascade,
    status      text not null,
    occurred_at timestamptz not null,
    primary key (order_id, status)
);

-- One full refund per order; the original charge stays untouched.
create table refunds (
    id          uuid primary key,
    order_id    uuid not null unique references ledger_entries (order_id) on delete cascade,
    amount      numeric not null check (amount >= 0),
    refunded_at timestamptz not null,
    operator_id uuid not null references users (id)
);

create table reviews (
    order_id    uuid not null references orders (id) on delete cascade,
    target      text not null check (target in ('RESTAURANT', 'COURIER')),
    target_id   uuid not null,
    customer_id uuid not null references users (id),
    rating      smallint not null check (rating between 1 and 5),
    body        text not null check (char_length(body) between 1 and 1000),
    created_at  timestamptz not null,
    primary key (order_id, target)
);
create index reviews_target on reviews (target, target_id, created_at desc);
