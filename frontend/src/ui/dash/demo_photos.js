// Photos for the seeded demo catalog, keyed by its fixed IDs. Uploaded images always take priority.
const PHOTOS = {
  '10000000-0000-0000-0000-000000000001': '/images/burger.webp',
  '10000000-0000-0000-0000-000000000002': '/images/pizza.webp',
  '20000000-0000-0000-0000-000000000001': '/images/burger.webp',
  '20000000-0000-0000-0000-000000000002': '/images/fries.webp',
  '20000000-0000-0000-0000-000000000003': '/images/pizza.webp',
  '20000000-0000-0000-0000-000000000004': '/images/garlic-bread.webp'
};

export const demoPhoto = (id) => PHOTOS[id] ?? '';
