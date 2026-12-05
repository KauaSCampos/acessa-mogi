import { Map, Search, History, User } from 'lucide-react';

export type TabId = 'map' | 'search' | 'history' | 'profile';

interface BottomNavBarProps {
  active: TabId;
  onChange: (tab: TabId) => void;
}

const TABS = [
  { id: 'map' as TabId, label: 'Mapa', Icon: Map },
  { id: 'search' as TabId, label: 'Buscar', Icon: Search },
  { id: 'history' as TabId, label: 'Histórico', Icon: History },
  { id: 'profile' as TabId, label: 'Perfil', Icon: User },
];

export function BottomNavBar({ active, onChange }: BottomNavBarProps) {
  return (
    <nav
      className="flex-shrink-0 flex items-stretch"
      style={{
        background: '#FFFFFF',
        borderTop: '1px solid #E0E0E0',
        height: 62,
        boxShadow: '0 -2px 8px rgba(0,0,0,0.07)',
      }}
      role="navigation"
      aria-label="Navegação principal"
    >
      {TABS.map(({ id, label, Icon }) => {
        const isActive = active === id;
        return (
          <button
            key={id}
            onClick={() => onChange(id)}
            className="flex-1 flex flex-col items-center justify-center gap-0.5"
            style={{
              background: 'transparent',
              border: 'none',
              cursor: 'pointer',
              minHeight: 62,
              position: 'relative',
              color: isActive ? '#1A73E8' : '#5F6368',
            }}
            aria-label={label}
            aria-current={isActive ? 'page' : undefined}
          >
            {isActive && (
              <div
                className="absolute rounded-full"
                style={{ top: 6, width: 56, height: 32, background: '#E8F0FE' }}
              />
            )}
            <Icon size={22} strokeWidth={isActive ? 2.2 : 1.8} style={{ position: 'relative', zIndex: 1 }} />
            <span
              style={{
                fontSize: 11,
                fontWeight: isActive ? 600 : 400,
                lineHeight: 1,
                position: 'relative',
                zIndex: 1,
                fontFamily: 'Roboto, sans-serif',
              }}
            >
              {label}
            </span>
          </button>
        );
      })}
    </nav>
  );
}
