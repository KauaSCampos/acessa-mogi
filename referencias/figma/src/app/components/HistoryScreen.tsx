import { CheckSquare, MessageSquare, Camera } from 'lucide-react';
import { MY_CONTRIBUTIONS, MY_PROFILE, getScoreColor, getScoreLabel } from '../data/mockData';

const TYPE_CONFIG = {
  checklist: { Icon: CheckSquare, color: '#1A73E8', bg: '#E8F0FE', label: 'Checklist enviado' },
  photo: { Icon: Camera, color: '#34A853', bg: '#E6F4EA', label: 'Fotos adicionadas' },
  review: { Icon: MessageSquare, color: '#F9AB00', bg: '#FEF7E0', label: 'Avaliação escrita' },
};

export function HistoryScreen() {
  return (
    <div className="flex flex-col h-full" style={{ background: '#F8F9FA' }}>
      {/* Header */}
      <div
        className="flex-shrink-0 px-5 pt-5 pb-4"
        style={{ background: '#FFFFFF', boxShadow: '0 1px 4px rgba(0,0,0,0.08)' }}
      >
        <h1 style={{ fontSize: 20, fontWeight: 700, color: '#202124', marginBottom: 2 }}>
          Minhas contribuições
        </h1>
        <p style={{ fontSize: 13, color: '#5F6368' }}>Histórico de avaliações e fotos enviadas</p>
      </div>

      <div className="flex-1 overflow-y-auto">
        {/* Stats summary */}
        <div className="px-4 pt-4 pb-2">
          <div className="grid grid-cols-3 gap-3">
            {[
              { value: MY_PROFILE.totalContributions, label: 'Avaliações', color: '#1A73E8', bg: '#E8F0FE', icon: '📋' },
              { value: MY_PROFILE.totalPhotos, label: 'Fotos', color: '#34A853', bg: '#E6F4EA', icon: '📸' },
              { value: MY_PROFILE.totalPoints, label: 'Pontos', color: '#F9AB00', bg: '#FEF7E0', icon: '⭐' },
            ].map((stat) => (
              <div
                key={stat.label}
                className="flex flex-col items-center justify-center rounded-2xl py-4"
                style={{ background: stat.bg }}
              >
                <span style={{ fontSize: 20, marginBottom: 2 }}>{stat.icon}</span>
                <span style={{ fontSize: 22, fontWeight: 800, color: stat.color, lineHeight: 1 }}>{stat.value}</span>
                <span style={{ fontSize: 11, color: '#5F6368', marginTop: 2 }}>{stat.label}</span>
              </div>
            ))}
          </div>
        </div>

        {/* Badges */}
        <div className="px-4 py-3">
          <p style={{ fontSize: 15, fontWeight: 700, color: '#202124', marginBottom: 10 }}>Conquistas</p>
          <div className="flex gap-3 overflow-x-auto pb-1" style={{ scrollbarWidth: 'none' }}>
            {MY_PROFILE.badges.map((badge) => (
              <div
                key={badge.id}
                className="flex-shrink-0 flex flex-col items-center gap-2 rounded-2xl py-3 px-4"
                style={{ background: '#FFFFFF', border: `1.5px solid ${badge.color}30`, minWidth: 90 }}
              >
                <span style={{ fontSize: 28 }}>{badge.icon}</span>
                <p style={{ fontSize: 11, fontWeight: 600, color: '#202124', textAlign: 'center', lineHeight: 1.3 }}>
                  {badge.label}
                </p>
              </div>
            ))}
            <div
              className="flex-shrink-0 flex flex-col items-center gap-2 rounded-2xl py-3 px-4"
              style={{ background: '#F1F3F4', border: '1.5px dashed #BDC1C6', minWidth: 90 }}
            >
              <span style={{ fontSize: 28, opacity: 0.4 }}>🏆</span>
              <p style={{ fontSize: 11, fontWeight: 500, color: '#9AA0A6', textAlign: 'center', lineHeight: 1.3 }}>
                Avaliador Ouro
              </p>
              <p style={{ fontSize: 10, color: '#BDC1C6', textAlign: 'center' }}>35/50 avaliações</p>
            </div>
          </div>
        </div>

        {/* Contributions timeline */}
        <div className="px-4 pb-6">
          <div className="flex items-center justify-between mb-10">
            <p style={{ fontSize: 15, fontWeight: 700, color: '#202124' }}>Atividade recente</p>
            <span style={{ fontSize: 13, color: '#1A73E8', fontWeight: 500 }}>Ver tudo</span>
          </div>

          <div className="relative">
            {/* Timeline line */}
            <div
              className="absolute"
              style={{ left: 19, top: 0, bottom: 0, width: 2, background: '#E8E8E8' }}
            />

            <div className="flex flex-col gap-4">
              {MY_CONTRIBUTIONS.map((contribution, idx) => {
                const config = TYPE_CONFIG[contribution.type];
                const { Icon } = config;
                const scoreColor = contribution.score ? getScoreColor(contribution.score) : '#5F6368';
                const scoreInfo = contribution.score ? getScoreLabel(contribution.score) : null;

                return (
                  <div key={contribution.id} className="flex gap-4 relative">
                    {/* Timeline dot */}
                    <div
                      className="flex items-center justify-center rounded-full flex-shrink-0 relative z-10"
                      style={{ width: 40, height: 40, background: config.bg, border: `2px solid ${config.color}` }}
                    >
                      <Icon size={18} color={config.color} strokeWidth={2} />
                    </div>

                    {/* Content */}
                    <div
                      className="flex-1 rounded-2xl p-4"
                      style={{ background: '#FFFFFF', border: '1.5px solid #E8E8E8', marginTop: 2 }}
                    >
                      <div className="flex items-start justify-between gap-2">
                        <div className="flex-1">
                          <p style={{ fontSize: 12, fontWeight: 600, color: config.color, textTransform: 'uppercase', letterSpacing: '0.4px' }}>
                            {config.label}
                          </p>
                          <p style={{ fontSize: 14, fontWeight: 600, color: '#202124', marginTop: 1 }}>
                            {contribution.establishmentName}
                          </p>
                          <p style={{ fontSize: 12, color: '#9AA0A6', marginTop: 1 }}>{contribution.date}</p>
                        </div>
                        <div className="flex flex-col items-end gap-1">
                          {contribution.score && (
                            <div
                              className="flex items-center justify-center rounded-full"
                              style={{ width: 40, height: 40, background: scoreInfo?.bg, border: `2px solid ${scoreColor}` }}
                            >
                              <span style={{ fontSize: 12, fontWeight: 700, color: scoreColor }}>{contribution.score}</span>
                            </div>
                          )}
                          {contribution.photosCount && (
                            <span style={{ fontSize: 12, color: '#34A853', fontWeight: 600 }}>
                              +{contribution.photosCount} foto{contribution.photosCount !== 1 ? 's' : ''}
                            </span>
                          )}
                        </div>
                      </div>

                      {contribution.comment && (
                        <p style={{ fontSize: 13, color: '#5F6368', marginTop: 8, lineHeight: 1.5, borderTop: '1px solid #F1F3F4', paddingTop: 8 }}>
                          "{contribution.comment}"
                        </p>
                      )}

                      <div className="flex items-center justify-between mt-3">
                        <span style={{ fontSize: 12, fontWeight: 600, color: '#34A853' }}>
                          +{contribution.points} pts
                        </span>
                        {contribution.verified && (
                          <span style={{ fontSize: 11, color: '#34A853', background: '#E6F4EA', borderRadius: 8, padding: '2px 8px', fontWeight: 500 }}>
                            ✓ Verificado
                          </span>
                        )}
                      </div>
                    </div>
                  </div>
                );
              })}
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
