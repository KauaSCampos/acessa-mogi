import { useState } from 'react';
import { Search, SlidersHorizontal, Navigation, Bell, MapPin, Star } from 'lucide-react';
import { establishments, getScoreColor, getScoreLabel, CATEGORIES } from '../data/mockData';
import { CityMapSVG } from './CityMapSVG';

interface MapHomeScreenProps {
  onEstablishmentSelect: (id: string) => void;
}

export function MapHomeScreen({ onEstablishmentSelect }: MapHomeScreenProps) {
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [filterCategory, setFilterCategory] = useState('all');

  function handlePinSelect(id: string) {
    setSelectedId(id);
  }

  function handleCardSelect(id: string) {
    onEstablishmentSelect(id);
  }

  const visiblePlaces = filterCategory === 'all'
    ? establishments
    : establishments.filter((e) => e.category === filterCategory);

  return (
    <div className="flex flex-col h-full" style={{ background: '#F8F9FA' }}>
      {/* Top header */}
      <div
        className="flex-shrink-0 px-4 pt-3 pb-2"
        style={{ background: '#FFFFFF', boxShadow: '0 1px 4px rgba(0,0,0,0.08)' }}
      >
        <div className="flex items-center justify-between mb-3">
          <div className="flex items-center gap-2">
            <span style={{ fontSize: 20 }}>♿</span>
            <div>
              <p style={{ fontSize: 12, color: '#5F6368', lineHeight: 1 }}>AcessaMogi</p>
              <p style={{ fontSize: 14, fontWeight: 600, color: '#202124', lineHeight: 1.2 }}>
                <MapPin size={12} style={{ display: 'inline', marginRight: 2 }} />
                Mogi das Cruzes, SP
              </p>
            </div>
          </div>
          <button
            className="flex items-center justify-center rounded-full"
            style={{ width: 40, height: 40, background: '#F1F3F4', border: 'none', cursor: 'pointer' }}
            aria-label="Notificações"
          >
            <Bell size={20} color="#5F6368" />
          </button>
        </div>

        {/* Search bar */}
        <button
          className="w-full flex items-center gap-3"
          style={{
            height: 48,
            background: '#F1F3F4',
            borderRadius: 24,
            padding: '0 16px',
            border: 'none',
            cursor: 'pointer',
            textAlign: 'left',
          }}
          aria-label="Buscar estabelecimentos"
        >
          <Search size={18} color="#5F6368" />
          <span style={{ fontSize: 15, color: '#9AA0A6', flex: 1 }}>Buscar estabelecimentos...</span>
          <div
            className="flex items-center justify-center rounded-full"
            style={{ width: 32, height: 32, background: '#1A73E8' }}
          >
            <SlidersHorizontal size={15} color="#FFFFFF" />
          </div>
        </button>

        {/* Category filter chips */}
        <div className="flex gap-2 overflow-x-auto pb-1 mt-3" style={{ scrollbarWidth: 'none' }}>
          {CATEGORIES.slice(0, 6).map((cat) => {
            const isActive = filterCategory === cat.id;
            return (
              <button
                key={cat.id}
                onClick={() => setFilterCategory(cat.id)}
                style={{
                  flexShrink: 0,
                  height: 34,
                  padding: '0 14px',
                  borderRadius: 17,
                  border: `1.5px solid ${isActive ? cat.color : '#E0E0E0'}`,
                  background: isActive ? cat.bgColor : '#FFFFFF',
                  fontSize: 13,
                  fontWeight: isActive ? 600 : 400,
                  color: isActive ? cat.color : '#5F6368',
                  cursor: 'pointer',
                  whiteSpace: 'nowrap',
                  fontFamily: 'Roboto, sans-serif',
                }}
                aria-pressed={isActive}
              >
                {cat.label}
              </button>
            );
          })}
        </div>
      </div>

      {/* Map area */}
      <div className="relative" style={{ flex: '0 0 310px' }}>
        <CityMapSVG
          selectedId={selectedId}
          onSelect={handlePinSelect}
          filterCategory={filterCategory}
        />

        {/* FAB — my location */}
        <button
          className="absolute flex items-center justify-center rounded-full shadow-lg"
          style={{
            bottom: 14,
            right: 14,
            width: 48,
            height: 48,
            background: '#FFFFFF',
            border: 'none',
            cursor: 'pointer',
            boxShadow: '0 3px 10px rgba(0,0,0,0.22)',
          }}
          aria-label="Minha localização"
        >
          <Navigation size={22} color="#1A73E8" />
        </button>

        {/* Legend */}
        <div
          className="absolute flex gap-3 items-center"
          style={{
            bottom: 14,
            left: 14,
            background: 'rgba(255,255,255,0.92)',
            borderRadius: 12,
            padding: '6px 10px',
            boxShadow: '0 2px 8px rgba(0,0,0,0.12)',
          }}
          aria-label="Legenda do mapa"
        >
          {[
            { color: '#34A853', label: 'Alta' },
            { color: '#F9AB00', label: 'Média' },
            { color: '#EA4335', label: 'Baixa' },
          ].map((item) => (
            <div key={item.label} className="flex items-center gap-1">
              <div style={{ width: 10, height: 10, borderRadius: '50%', background: item.color }} />
              <span style={{ fontSize: 10, color: '#5F6368', fontFamily: 'Roboto, sans-serif' }}>
                {item.label}
              </span>
            </div>
          ))}
        </div>
      </div>

      {/* Bottom — Nearby places */}
      <div className="flex-1 overflow-hidden flex flex-col" style={{ background: '#FFFFFF', borderTopLeftRadius: 20, borderTopRightRadius: 20, boxShadow: '0 -3px 12px rgba(0,0,0,0.08)' }}>
        {/* Handle */}
        <div className="flex justify-center pt-3 pb-2">
          <div style={{ width: 36, height: 4, background: '#E0E0E0', borderRadius: 2 }} />
        </div>

        <div className="flex items-center justify-between px-5 mb-3">
          <p style={{ fontSize: 15, fontWeight: 700, color: '#202124' }}>Perto de você</p>
          <span style={{ fontSize: 13, color: '#1A73E8', fontWeight: 500 }}>
            {visiblePlaces.length} locais
          </span>
        </div>

        {/* Horizontal scroll cards */}
        <div className="flex gap-3 overflow-x-auto px-5 pb-4" style={{ scrollbarWidth: 'none' }}>
          {visiblePlaces.map((est) => {
            const scoreInfo = getScoreLabel(est.score);
            const scoreColor = getScoreColor(est.score);
            const isSelected = selectedId === est.id;
            return (
              <button
                key={est.id}
                onClick={() => handleCardSelect(est.id)}
                className="flex-shrink-0 flex flex-col text-left"
                style={{
                  width: 190,
                  background: isSelected ? '#E8F0FE' : '#F8F9FA',
                  borderRadius: 16,
                  border: `1.5px solid ${isSelected ? '#1A73E8' : '#E8E8E8'}`,
                  padding: 12,
                  cursor: 'pointer',
                  overflow: 'hidden',
                }}
                aria-label={`${est.name}, acessibilidade ${est.score}%`}
              >
                {/* Photo */}
                <div
                  className="rounded-xl overflow-hidden mb-2 flex-shrink-0"
                  style={{ width: '100%', height: 90 }}
                >
                  <img
                    src={est.photoUrl}
                    alt={est.name}
                    style={{ width: '100%', height: '100%', objectFit: 'cover' }}
                  />
                </div>

                {/* Score badge */}
                <div
                  className="flex items-center gap-1.5 rounded-full px-2 py-0.5 mb-1.5"
                  style={{ background: scoreInfo.bg, alignSelf: 'flex-start' }}
                >
                  <div style={{ width: 7, height: 7, borderRadius: '50%', background: scoreColor }} />
                  <span style={{ fontSize: 11, fontWeight: 600, color: scoreInfo.color }}>
                    {est.score}% — {scoreInfo.label.replace(' acessibilidade', '')}
                  </span>
                </div>

                <p style={{ fontSize: 13, fontWeight: 700, color: '#202124', lineHeight: 1.3, marginBottom: 2 }}>
                  {est.name}
                </p>
                <p style={{ fontSize: 11, color: '#5F6368' }}>{est.categoryLabel} • {est.distance}</p>

                <div className="flex items-center gap-1 mt-1.5">
                  <Star size={11} color="#F9AB00" fill="#F9AB00" />
                  <span style={{ fontSize: 11, color: '#5F6368' }}>
                    {est.totalRatings} avaliações
                  </span>
                </div>
              </button>
            );
          })}
        </div>
      </div>
    </div>
  );
}
