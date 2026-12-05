import { Settings, Bell, HelpCircle, LogOut, ChevronRight, Shield, Edit3 } from 'lucide-react';
import { Accessibility, Eye, Ear } from 'lucide-react';
import { MY_PROFILE, DISABILITY_TYPES } from '../data/mockData';

const DISABILITY_ICONS: Record<string, React.FC<any>> = { Accessibility, Eye, Ear };

const SETTINGS_SECTIONS = [
  {
    title: 'Conta',
    items: [
      { icon: Edit3, label: 'Editar perfil', color: '#1A73E8' },
      { icon: Bell, label: 'Notificações', color: '#1A73E8', trailing: 'Ativadas' },
      { icon: Shield, label: 'Privacidade e dados', color: '#1A73E8' },
    ],
  },
  {
    title: 'Aplicativo',
    items: [
      { icon: Settings, label: 'Configurações', color: '#5F6368' },
      { icon: HelpCircle, label: 'Ajuda e suporte', color: '#5F6368' },
    ],
  },
];

export function ProfileScreen() {
  return (
    <div className="flex flex-col h-full" style={{ background: '#F8F9FA' }}>
      {/* Header */}
      <div
        className="flex-shrink-0 pb-5"
        style={{ background: 'linear-gradient(135deg, #1A73E8, #1557B0)' }}
      >
        <div className="flex items-center justify-between px-5 pt-4 pb-5">
          <h1 style={{ fontSize: 18, fontWeight: 700, color: '#FFFFFF' }}>Meu Perfil</h1>
          <button
            className="flex items-center justify-center rounded-full"
            style={{ width: 36, height: 36, background: 'rgba(255,255,255,0.2)', border: 'none', cursor: 'pointer' }}
            aria-label="Configurações"
          >
            <Settings size={18} color="#FFFFFF" />
          </button>
        </div>

        {/* Avatar + name */}
        <div className="flex flex-col items-center px-5">
          <div
            className="flex items-center justify-center rounded-full mb-3"
            style={{
              width: 84,
              height: 84,
              background: '#FFFFFF',
              border: '4px solid rgba(255,255,255,0.4)',
              fontSize: 28,
              fontWeight: 700,
              color: '#1A73E8',
            }}
          >
            {MY_PROFILE.initials}
          </div>
          <p style={{ fontSize: 20, fontWeight: 700, color: '#FFFFFF' }}>{MY_PROFILE.name}</p>
          <p style={{ fontSize: 13, color: 'rgba(255,255,255,0.75)', marginTop: 2 }}>{MY_PROFILE.username}</p>
          <p style={{ fontSize: 12, color: 'rgba(255,255,255,0.6)', marginTop: 4 }}>
            Membro desde {MY_PROFILE.memberSince}
          </p>

          {/* Disability badges */}
          <div className="flex gap-2 mt-3 flex-wrap justify-center">
            {MY_PROFILE.disabilities.map((d) => {
              const dt = DISABILITY_TYPES.find((t) => t.id === d);
              if (!dt) return null;
              const IconComp = DISABILITY_ICONS[dt.icon];
              return (
                <div
                  key={d}
                  className="flex items-center gap-1.5 rounded-full px-3 py-1.5"
                  style={{ background: 'rgba(255,255,255,0.2)' }}
                >
                  <IconComp size={13} color="#FFFFFF" strokeWidth={2} />
                  <span style={{ fontSize: 12, fontWeight: 500, color: '#FFFFFF' }}>{dt.label}</span>
                </div>
              );
            })}
          </div>
        </div>
      </div>

      <div className="flex-1 overflow-y-auto">
        {/* Stats grid */}
        <div className="mx-4 -mt-5 rounded-2xl p-4 relative z-10" style={{ background: '#FFFFFF', boxShadow: '0 4px 16px rgba(0,0,0,0.1)' }}>
          <div className="grid grid-cols-3 gap-3">
            {[
              { value: MY_PROFILE.totalContributions, label: 'Avaliações', sub: `${MY_PROFILE.verifiedRatings} verificadas`, color: '#1A73E8' },
              { value: MY_PROFILE.totalPhotos, label: 'Fotos', sub: 'compartilhadas', color: '#34A853' },
              { value: MY_PROFILE.totalPoints, label: 'Pontos', sub: 'acumulados', color: '#F9AB00' },
            ].map((stat) => (
              <div key={stat.label} className="flex flex-col items-center text-center py-2">
                <span style={{ fontSize: 24, fontWeight: 800, color: stat.color }}>{stat.value}</span>
                <span style={{ fontSize: 12, fontWeight: 600, color: '#202124', lineHeight: 1.2 }}>{stat.label}</span>
                <span style={{ fontSize: 10, color: '#9AA0A6', marginTop: 1 }}>{stat.sub}</span>
              </div>
            ))}
          </div>
        </div>

        {/* Badges */}
        <div className="px-4 mt-5">
          <div className="flex items-center justify-between mb-3">
            <p style={{ fontSize: 15, fontWeight: 700, color: '#202124' }}>Conquistas</p>
            <span style={{ fontSize: 13, color: '#1A73E8', fontWeight: 500 }}>Ver todas</span>
          </div>
          <div className="flex gap-3">
            {MY_PROFILE.badges.map((badge) => (
              <div
                key={badge.id}
                className="flex-1 flex flex-col items-center gap-2 rounded-2xl py-3"
                style={{ background: '#FFFFFF', border: '1.5px solid #E8E8E8' }}
              >
                <span style={{ fontSize: 26 }}>{badge.icon}</span>
                <p style={{ fontSize: 11, fontWeight: 600, color: '#202124', textAlign: 'center', lineHeight: 1.3 }}>
                  {badge.label}
                </p>
              </div>
            ))}
          </div>
        </div>

        {/* Accuracy bar */}
        <div className="mx-4 mt-4 rounded-2xl p-4" style={{ background: '#E6F4EA', border: '1px solid #A8D5B5' }}>
          <div className="flex items-center justify-between mb-2">
            <p style={{ fontSize: 13, fontWeight: 600, color: '#1B5E20' }}>Taxa de precisão das avaliações</p>
            <span style={{ fontSize: 16, fontWeight: 800, color: '#34A853' }}>
              {Math.round((MY_PROFILE.verifiedRatings / MY_PROFILE.totalContributions) * 100)}%
            </span>
          </div>
          <div style={{ height: 8, background: 'rgba(0,0,0,0.1)', borderRadius: 4, overflow: 'hidden' }}>
            <div
              style={{
                height: '100%',
                width: `${Math.round((MY_PROFILE.verifiedRatings / MY_PROFILE.totalContributions) * 100)}%`,
                background: '#34A853',
                borderRadius: 4,
              }}
            />
          </div>
          <p style={{ fontSize: 11, color: '#388E3C', marginTop: 6 }}>
            {MY_PROFILE.verifiedRatings} de {MY_PROFILE.totalContributions} avaliações verificadas pela comunidade
          </p>
        </div>

        {/* Settings sections */}
        {SETTINGS_SECTIONS.map((section) => (
          <div key={section.title} className="mx-4 mt-4">
            <p style={{ fontSize: 12, fontWeight: 600, color: '#9AA0A6', textTransform: 'uppercase', letterSpacing: '0.5px', marginBottom: 8 }}>
              {section.title}
            </p>
            <div className="rounded-2xl overflow-hidden" style={{ background: '#FFFFFF', border: '1.5px solid #E8E8E8' }}>
              {section.items.map((item, idx) => (
                <button
                  key={item.label}
                  className="w-full flex items-center gap-3 px-4"
                  style={{
                    minHeight: 52,
                    background: 'none',
                    border: 'none',
                    borderBottom: idx < section.items.length - 1 ? '1px solid #F1F3F4' : 'none',
                    cursor: 'pointer',
                    textAlign: 'left',
                  }}
                  aria-label={item.label}
                >
                  <div
                    className="flex items-center justify-center rounded-full flex-shrink-0"
                    style={{ width: 34, height: 34, background: `${item.color}15` }}
                  >
                    <item.icon size={17} color={item.color} strokeWidth={2} />
                  </div>
                  <span style={{ flex: 1, fontSize: 14, color: '#202124' }}>{item.label}</span>
                  {'trailing' in item && item.trailing && (
                    <span style={{ fontSize: 13, color: '#34A853', fontWeight: 500 }}>{item.trailing}</span>
                  )}
                  <ChevronRight size={16} color="#BDC1C6" />
                </button>
              ))}
            </div>
          </div>
        ))}

        {/* Logout */}
        <div className="mx-4 mt-4 mb-6">
          <button
            className="w-full flex items-center justify-center gap-2 rounded-2xl"
            style={{ height: 52, background: '#FCE8E6', border: '1.5px solid #F5BEBC', cursor: 'pointer' }}
            aria-label="Sair da conta"
          >
            <LogOut size={18} color="#EA4335" />
            <span style={{ fontSize: 14, fontWeight: 600, color: '#EA4335' }}>Sair da conta</span>
          </button>
        </div>
      </div>
    </div>
  );
}
