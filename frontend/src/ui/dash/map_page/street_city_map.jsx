import React, { useEffect, useRef, useState } from 'react';
import L from 'leaflet';
import 'leaflet/dist/leaflet.css';
import { bandStyle, courierStyle, markerLabel } from './map_bands';

// Real street map from OpenStreetMap. No API key needed; dark mode is a CSS filter on the tiles.
const TILE_URL = 'https://tile.openstreetmap.org/{z}/{x}/{y}.png';
const ATTRIBUTION = '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors';
const MONTREAL_CENTER = [45.5017, -73.5673];
const DEFAULT_ZOOM = 12;
const MIN_ZOOM = 10;
const MAX_ZOOM = 18;
const FIT_PADDING = [48, 48];
const MONTREAL_LIMITS = [[45.37, -74.01], [45.74, -73.44]];

const escapeHtml = (text) => String(text).replace(/[&<>"']/g, (char) => `&#${char.charCodeAt(0)};`);

function restaurantIcon(restaurant, showLabels, selected) {
  const style = bandStyle(restaurant.band);
  const label = showLabels ? `<span class="gmap-label">${escapeHtml(markerLabel(restaurant))}</span>` : '';
  return L.divIcon({
    className: 'street-marker',
    iconSize: [28, 28],
    iconAnchor: [14, 14],
    html: `<div class="gmap-restaurant${selected ? ' is-selected' : ''}"><span class="gmap-dot" style="background:${style.color}"></span>${label}</div>`
  });
}

function courierIcon(courier) {
  const style = courierStyle(courier.status);
  return L.divIcon({
    className: 'street-marker',
    iconSize: [22, 22],
    iconAnchor: [11, 11],
    html: `<div class="gmap-courier"><span class="gmap-diamond" style="background:${style.color}"></span><span class="gmap-badge">${escapeHtml(style.badge)}</span></div>`
  });
}

export default function StreetCityMap({ restaurants, couriers, bounds, showLabels, selectedId, onSelect }) {
  const containerRef = useRef(null);
  const mapRef = useRef(null);
  const layerRef = useRef(null);
  const autoFitRef = useRef(true);
  const fittingRef = useRef(false);
  const onSelectRef = useRef(onSelect);
  const [autoFit, setAutoFit] = useState(true);
  const [fitVersion, setFitVersion] = useState(0);

  onSelectRef.current = onSelect;
  autoFitRef.current = autoFit;

  // Create the map once.
  useEffect(() => {
    const map = L.map(containerRef.current, {
      center: MONTREAL_CENTER,
      zoom: DEFAULT_ZOOM,
      minZoom: MIN_ZOOM,
      maxZoom: MAX_ZOOM,
      maxBounds: MONTREAL_LIMITS,
      maxBoundsViscosity: 0.6,
      scrollWheelZoom: false,
      zoomControl: true
    });
    L.tileLayer(TILE_URL, { attribution: ATTRIBUTION, maxZoom: 19 }).addTo(map);
    layerRef.current = L.layerGroup().addTo(map);
    mapRef.current = map;

    // Scroll-zoom only after the user clicks into the map, so the page still scrolls normally.
    map.on('click', () => map.scrollWheelZoom.enable());
    map.on('mouseout', () => map.scrollWheelZoom.disable());
    const stopAutoFit = () => { if (!fittingRef.current) setAutoFit(false); };
    map.on('dragstart', stopAutoFit);
    map.on('zoomstart', stopAutoFit);

    const resize = new ResizeObserver(() => map.invalidateSize());
    resize.observe(containerRef.current);

    return () => {
      resize.disconnect();
      map.remove();
      mapRef.current = null;
    };
  }, []);

  // Redraw markers whenever the data changes.
  useEffect(() => {
    const layer = layerRef.current;
    if (!layer) return;
    layer.clearLayers();
    couriers.forEach((courier) => {
      const style = courierStyle(courier.status);
      L.marker([courier.latitude, courier.longitude], {
        icon: courierIcon(courier),
        interactive: false,
        keyboard: false,
        zIndexOffset: 500,
        title: `Courier ${courier.id} · ${style.label}${courier.area ? ` · ${courier.area}` : ''}`
      }).addTo(layer);
    });
    restaurants.forEach((restaurant) => {
      const selected = restaurant.id === selectedId;
      const marker = L.marker([restaurant.latitude, restaurant.longitude], {
        icon: restaurantIcon(restaurant, showLabels, selected),
        title: markerLabel(restaurant),
        alt: `${markerLabel(restaurant)}, ${bandStyle(restaurant.band).label.toLowerCase()} band`,
        riseOnHover: true,
        zIndexOffset: selected ? 2000 : 1000
      }).addTo(layer);
      marker.on('click', () => onSelectRef.current(restaurant.id));
      marker.on('keypress', (event) => {
        if (event.originalEvent.key === 'Enter' || event.originalEvent.key === ' ') onSelectRef.current(restaurant.id);
      });
    });
  }, [restaurants, couriers, showLabels, selectedId]);

  // Keep everything in view until the user pans or zooms on their own.
  const { minLat, maxLat, minLon, maxLon } = bounds ?? {};
  useEffect(() => {
    const map = mapRef.current;
    if (!map || !autoFit || minLat === undefined) return;
    fittingRef.current = true;
    map.fitBounds([[minLat, minLon], [maxLat, maxLon]], { padding: FIT_PADDING, animate: false });
    fittingRef.current = false;
  }, [autoFit, fitVersion, minLat, maxLat, minLon, maxLon]);

  const fitAll = () => {
    setAutoFit(true);
    setFitVersion((value) => value + 1);
  };

  return (
    <div className="gmap-canvas street-map" role="group" aria-label="City map canvas">
      {bounds && (
        <button className="secondary-button gmap-fit" type="button" aria-pressed={autoFit} onClick={fitAll}>
          Fit all
        </button>
      )}
      <div ref={containerRef} className="street-map-surface" />
    </div>
  );
}
