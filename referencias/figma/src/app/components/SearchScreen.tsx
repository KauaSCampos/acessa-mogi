import { useState } from 'react';
import { Search, X, SlidersHorizontal, Star, MapPin, ChevronRight } from 'lucide-react';
import {
  Utensils, HeartPulse, ShoppingBag, Landmark, Pill, GraduationCap, Building2, LayoutGrid,
} from 'lucide-react';
import { establishments, getScoreColor, getScoreLabel, CATEGORIES } from '../data/mockData';

const ICON_MAP: Record<string, React.FC<any>> = {
  Utensils, HeartPulse, ShoppingBag, Landmark, Pill, GraduationCap, Building2, LayoutGrid,
};

const RECENT_SEARCHES = ['Banco acessível', 'Restaurante com rampa', 'Farmácia Braz Cubas'];

const FILTERS = [
  { id: 'ramp', label: 'Rampa de acesso' },
  { id: 'elevator', label: 'Elevador' },
  { id: 'parking', label: 'Estacionamento PCD' },
  { id: 'libras', label: 'Atendimento em Libras' },
  { id: 'braille', label: 'Informações em Braille' },
  { id: 'bathroom', label: 'Banheiro adaptado' },
];

interface SearchScreenProps {
  onEstablishmentSelect: (id: string) => void;
}

export function SearchScreen({ onEstablishmentSelect }: SearchScreenProps) {
  const [query, setQuery] = useState('');
  const [activeCategory, setActiveCategory] = useState('all');
  const [activeFilters, setActiveFilters] = useState<string[]>([]);
  const [showFilters, setShowFilters] = useState(false);

  const filteredResults = establishments.filter((e) => {
    const matchesQuery = query === '' || e.name.toLowerCase().includes(query.toLowerCase()) || e.neighborhood.toLowerCase().includes(query.toLowerCase());
    const matchesCat = activeCategory === 'all' || e.category === activeCategory;
    return matchesQuery && matchesCat;
  });

  function toggleFilter(id: string) {
    setActiveFilters((prev) => prev.includes(id) ? prev.filter((f) => f !== id) : [...prev, id]);
  }

  return (
    <div className="flex flex-col h-full" style={{ background: '#F8F9FA' }}>
      {/* Search header */}
      <div className="flex-shrink-0 px-4 pt-4 pb-3" style={{ background: '#FFFFFF', boxShadow: '0 1px 4px rgba(0,0,0,0.08)' }}>
        <div className="flex items-center gap-3 mb-3">
          {/* Search input */}
          <div
            className="flex items-center gap-2 flex-1"
            style={{
              height: 48,
              background: '#F1F3F4',
              borderRadius: 24,
              padding: '0 16px',
              border: query ? '2px solid #1A73E8' : '2px solid transparent',
            }}
          >
            <Search size={18} color="#5F6368" />
            <input
              type="text"
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              placeholder="Buscar local ou categoria..."
              style={{
                flex: 1, background: 'transparent', border: 'none', outline: 'none',
                fontSize: 15, color: '#202124', fontFamily: 'Roboto, sans-serif',
              }}
              aria-label="Campo de busca"
            />
            {query && (
              <button onClick={() => setQuery('')} aria-label="Limpar busca">
                <X size={16} color="#5F6368" />
              </button>
            )}
          </div>

          {/* Filter button */}
          <button
            onClick={() => setShowFilters(!showFilters)}
            className="flex items-center justify-center rounded-full"
            style={{
              width: 48,
              height: 48,
              background: activeFilters.length > 0 ? '#E8F0FE' : '#F1F3F4',
              border: `2px solid ${activeFilters.length > 0 ? '#1A73E8' : 'transparent'}`,
              cursor: 'pointer',
              position: 'relative',
            }}
            aria-label="Filtros de acessibilidade"
            aria-expanded={showFilters}
          >
            <SlidersHorizontal size={20} color={activeFilters.length > 0 ? '#1A73E8' : '#5F6368'} />
            {activeFilters.length > 0 && (
              <div
                className="absolute -top-1 -right-1 flex items-center justify-center rounded-full"
                style={{ width: 18, height: 18, background: '#1A73E8' }}
              >
                <span style={{ fontSize: 10, color: '#FFFFFF', fontWeight: 700 }}>{activeFilters.length}</span>
              </div>
            )}
          </button>
        </div>

        {/* Accessibility filters dropdown */}
        {showFilters && (
          <div className="mb-3">
            <p style={{ fontSize: 12, fontWeight: 600, color: '#5F6368', marginBottom: 8, letterSpacing: '0.5px' }}>
              FILTRAR POR RECURSO
            </p>
            <div className="flex flex-wrap gap-2">
              {FILTERS.map((f) => {
                const isActive = activeFilters.includes(f.id);
                return (
                  <button
                    key={f.id}
                    onClick={() => toggleFilter(f.id)}
                    style={{
                      height: 32,
                      padding: '0 12px',
                      borderRadius: 16,
                      border: `1.5px solid ${isActive ? '#1A73E8' : '#E0E0E0'}`,
                      background: isActive ? '#E8F0FE' : '#FFFFFF',
                      fontSize: 12,
                      fontWeight: isActive ? 600 : 400,
                      color: isActive ? '#1A73E8' : '#5F6368',
                      cursor: 'pointer',
                      fontFamily: 'Roboto, sans-serif',
                    }}
                    aria-pressed={isActive}
                  >
                    {f.label}
                  </button>
                );
              })}
            </div>
          </div>
        )}
      </div>

      <div className="flex-1 overflow-y-auto">
        {!query ? (
          <div>
            {/* Categories grid */}
            <div className="px-4 pt-5 pb-3">
              <p style={{ fontSize: 15, fontWeight: 700, color: '#202124', marginBottom: 12 }}>Categorias</p>
              <div className="grid grid-cols-4 gap-3">
                {CATEGORIES.slice(1).map((cat) => {
                  const IconComp = ICON_MAP[cat.icon];
                  const isActive = activeCategory === cat.id;
                  return (
                    <button
                      key={cat.id}
                      onClick={() => setActiveCategory(isActive ? 'all' : cat.id)}
                      className="flex flex-col items-center gap-2"
                      style={{
                        background: isActive ? cat.bgColor : '#FFFFFF',
                        borderRadius: 16,
                        padding: '14px 4px',
                        border: `1.5px solid ${isActive ? cat.color : '#E8E8E8'}`,
                        cursor: 'pointer',
                      }}
                      aria-pressed={isActive}
                      aria-label={cat.label}
                    >
                      <div
                        className="flex items-center justify-center rounded-xl"
                        style={{ width: 44, height: 44, background: cat.bgColor }}
                      >
                        {IconComp && <IconComp size={22} color={cat.color} strokeWidth={1.8} />}
                      </div>
                      <span style={{ fontSize: 10.5, fontWeight: 500, color: isActive ? cat.color : '#5F6368', textAlign: 'center', lineHeight: 1.2 }}>
                        {cat.label}
                      </span>
                    </button>
                  );
                })}
              </div>
            </div>

            {/* Recent searches */}
            <div className="px-4 py-3">
              <p style={{ fontSize: 15, fontWeight: 700, color: '#202124', marginBottom: 8 }}>Buscas recentes</p>
              {RECENT_SEARCHES.map((s) => (
                <button
                  key={s}
                  onClick={() => setQuery(s)}
                  className="w-full flex items-center gap-3 py-3"
                  style={{ background: 'none', border: 'none', borderBottom: '1px solid #F1F3F4', cursor: 'pointer', textAlign: 'left' }}
                >
                  <div className="flex items-center justify-center rounded-full" style={{ width: 36, height: 36, background: '#F1F3F4', flexShrink: 0 }}>
                    <Search size={16} color="#9AA0A6" />
                  </div>
                  <span style={{ fontSize: 14, color: '#202124', flex: 1 }}>{s}</span>
                  <ChevronRight size={16} color="#9AA0A6" />
                </button>
              ))}
            </div>
          </div>
        ) : (
          /* Search results */
          <div className="px-4 pt-4">
            <p style={{ fontSize: 13, color: '#5F6368', marginBottom: 12 }}>
              {filteredResults.length} resultado{filteredResults.length !== 1 ? 's' : ''} encontrado{filteredResults.length !== 1 ? 's' : ''}
            </p>
            <div className="flex flex-col gap-3">
              {filteredResults.map((est) => {
                const scoreColor = getScoreColor(est.score);
                const scoreInfo = getScoreLabel(est.score);
                return (
                  <button
                    key={est.id}
                    onClick={() => onEstablishmentSelect(est.id)}
                    className="flex items-center gap-3 text-left"
                    style={{
                      background: '#FFFFFF',
                      borderRadius: 16,
                      padding: 14,
                      border: '1.5px solid #E8E8E8',
                      cursor: 'pointer',
                    }}
                    aria-label={`${est.name}, ${scoreInfo.label} ${est.score}%`}
                  >
                    <div className="rounded-xl overflow-hidden flex-shrink-0" style={{ width: 64, height: 64 }}>
                      <img src={est.photoUrl} alt={est.name} style={{ width: '100%', height: '100%', objectFit: 'cover' }} />
                    </div>
                    <div className="flex-1 min-w-0">
                      <div className="flex items-start justify-between gap-2">
                        <p style={{ fontSize: 14, fontWeight: 700, color: '#202124', lineHeight: 1.3 }}>{est.name}</p>
                        <div
                          className="flex-shrink-0 flex items-center justify-center rounded-full"
                          style={{ width: 36, height: 36, background: scoreInfo.bg, flexShrink: 0 }}
                        >
                          <span style={{ fontSize: 12, fontWeight: 700, color: scoreColor }}>{est.score}</span>
                        </div>
                      </div>
                      <p style={{ fontSize: 12, color: '#5F6368', marginTop: 2 }}>
                        {est.categoryLabel} • {est.neighborhood}
                      </p>
                      <div className="flex items-center gap-3 mt-2">
                        <span className="flex items-center gap-1">
                          <MapPin size={11} color="#9AA0A6" />
                          <span style={{ fontSize: 11, color: '#9AA0A6' }}>{est.distance}</span>
                        </span>
                        <span className="flex items-center gap-1">
                          <Star size={11} color="#F9AB00" fill="#F9AB00" />
                          <span style={{ fontSize: 11, color: '#9AA0A6' }}>{est.totalRatings}</span>
                        </span>
                        {est.isVerified && (
                          <span style={{ fontSize: 10, color: '#34A853', fontWeight: 600, background: '#E6F4EA', borderRadius: 8, padding: '1px 6px' }}>
                            ✓ Verificado
                          </span>
                        )}
                      </div>
                    </div>
                  </button>
                );
              })}
            </div>
          </div>
        )}
      </div>
    </div>
  );
}
