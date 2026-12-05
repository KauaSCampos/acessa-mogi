import { ChevronLeft, MapPin, Clock, Phone, Star, Share2, Camera, CheckSquare, BadgeCheck } from 'lucide-react';
import { establishments, reviews, getScoreColor, getScoreLabel } from '../data/mockData';

const FEATURE_LABELS: Record<string, { label: string; emoji: string }> = {
  ramp: { label: 'Rampa', emoji: '♿' },
  elevator: { label: 'Elevador', emoji: '🛗' },
  accessibleBathroom: { label: 'Banheiro PCD', emoji: '🚻' },
  accessibleParking: { label: 'Estacionamento', emoji: '🅿️' },
  tactileFloor: { label: 'Piso tátil', emoji: '👣' },
  wideEntrance: { label: 'Entrada larga', emoji: '🚪' },
  braille: { label: 'Braille', emoji: '⠿' },
  libras: { label: 'Libras', emoji: '🤟' },
  audioDescription: { label: 'Áudio-desc.', emoji: '🔊' },
  inductionLoop: { label: 'Loop Indução', emoji: '📡' },
  visualAlert: { label: 'Alerta visual', emoji: '🔔' },
  noStairs: { label: 'Sem degraus', emoji: '✅' },
};

const DISABILITY_LABELS: Record<string, { label: string; color: string; bg: string }> = {
  motor: { label: 'Motora', color: '#1A73E8', bg: '#E8F0FE' },
  visual: { label: 'Visual', color: '#34A853', bg: '#E6F4EA' },
  auditory: { label: 'Auditiva', color: '#F9AB00', bg: '#FEF7E0' },
};

interface EstablishmentDetailProps {
  id: string;
  onBack: () => void;
  onChecklist: () => void;
  onPhotos: () => void;
}

export function EstablishmentDetail({ id, onBack, onChecklist, onPhotos }: EstablishmentDetailProps) {
  const est = establishments.find((e) => e.id === id);
  if (!est) return null;

  const scoreColor = getScoreColor(est.score);
  const scoreInfo = getScoreLabel(est.score);
  const estReviews = reviews.filter((r) => r.establishmentId === id);

  const presentFeatures = Object.entries(est.features)
    .filter(([, v]) => v)
    .map(([k]) => FEATURE_LABELS[k])
    .filter(Boolean);

  const absentFeatures = Object.entries(est.features)
    .filter(([, v]) => !v)
    .map(([k]) => FEATURE_LABELS[k])
    .filter(Boolean);

  return (
    <div className="flex flex-col h-full" style={{ background: '#F8F9FA' }}>
      {/* Hero image */}
      <div className="flex-shrink-0 relative" style={{ height: 200 }}>
        <img
          src={est.photoUrl}
          alt={`Fachada de ${est.name}`}
          style={{ width: '100%', height: '100%', objectFit: 'cover' }}
        />
        <div style={{ position: 'absolute', inset: 0, background: 'linear-gradient(to bottom, rgba(0,0,0,0.3) 0%, transparent 50%)' }} />

        {/* Back button */}
        <button
          onClick={onBack}
          className="absolute top-4 left-4 flex items-center justify-center rounded-full"
          style={{ width: 40, height: 40, background: 'rgba(255,255,255,0.9)', border: 'none', cursor: 'pointer', boxShadow: '0 2px 8px rgba(0,0,0,0.2)' }}
          aria-label="Voltar"
        >
          <ChevronLeft size={22} color="#202124" />
        </button>

        {/* Share button */}
        <button
          className="absolute top-4 right-4 flex items-center justify-center rounded-full"
          style={{ width: 40, height: 40, background: 'rgba(255,255,255,0.9)', border: 'none', cursor: 'pointer', boxShadow: '0 2px 8px rgba(0,0,0,0.2)' }}
          aria-label="Compartilhar"
        >
          <Share2 size={18} color="#202124" />
        </button>
      </div>

      <div className="flex-1 overflow-y-auto">
        {/* Main info card */}
        <div className="mx-4 -mt-6 rounded-2xl p-5 relative z-10" style={{ background: '#FFFFFF', boxShadow: '0 4px 16px rgba(0,0,0,0.1)' }}>
          <div className="flex items-start justify-between gap-3">
            <div className="flex-1">
              <div className="flex items-center gap-2 mb-1">
                <span style={{ fontSize: 12, fontWeight: 500, color: '#5F6368', background: '#F1F3F4', borderRadius: 8, padding: '2px 8px' }}>
                  {est.categoryLabel}
                </span>
                {est.isVerified && (
                  <span className="flex items-center gap-1" style={{ fontSize: 11, fontWeight: 600, color: '#34A853' }}>
                    <BadgeCheck size={13} color="#34A853" />
                    Verificado
                  </span>
                )}
              </div>
              <h1 style={{ fontSize: 20, fontWeight: 700, color: '#202124', lineHeight: 1.3 }}>{est.name}</h1>
              <p style={{ fontSize: 13, color: '#5F6368', marginTop: 4 }}>{est.neighborhood} • {est.distance}</p>
            </div>

            {/* Score circle */}
            <div
              className="flex flex-col items-center justify-center rounded-full flex-shrink-0"
              style={{ width: 60, height: 60, background: scoreInfo.bg, border: `3px solid ${scoreColor}` }}
            >
              <span style={{ fontSize: 18, fontWeight: 800, color: scoreColor, lineHeight: 1 }}>{est.score}</span>
              <span style={{ fontSize: 9, color: scoreColor, fontWeight: 500, lineHeight: 1 }}>/ 100</span>
            </div>
          </div>

          {/* Score bar */}
          <div className="mt-3">
            <div className="flex justify-between items-center mb-1">
              <span style={{ fontSize: 12, fontWeight: 600, color: scoreInfo.color }}>{scoreInfo.label}</span>
              <span className="flex items-center gap-1">
                <Star size={12} color="#F9AB00" fill="#F9AB00" />
                <span style={{ fontSize: 12, color: '#5F6368' }}>{est.totalRatings} avaliações</span>
              </span>
            </div>
            <div style={{ height: 6, background: '#F1F3F4', borderRadius: 3, overflow: 'hidden' }}>
              <div
                style={{ height: '100%', width: `${est.score}%`, background: scoreColor, borderRadius: 3, transition: 'width 0.6s ease' }}
              />
            </div>
          </div>
        </div>

        {/* Info rows */}
        <div className="mx-4 mt-3 rounded-2xl overflow-hidden" style={{ background: '#FFFFFF', border: '1px solid #E8E8E8' }}>
          {[
            { Icon: MapPin, text: est.address, sub: est.neighborhood },
            { Icon: Clock, text: est.hours },
            { Icon: Phone, text: est.phone },
          ].map(({ Icon, text, sub }, i) => (
            <div
              key={i}
              className="flex items-center gap-3 px-4 py-3"
              style={{ borderBottom: i < 2 ? '1px solid #F1F3F4' : 'none' }}
            >
              <div className="flex items-center justify-center rounded-full flex-shrink-0" style={{ width: 36, height: 36, background: '#E8F0FE' }}>
                <Icon size={17} color="#1A73E8" />
              </div>
              <div>
                <p style={{ fontSize: 14, color: '#202124' }}>{text}</p>
                {sub && <p style={{ fontSize: 12, color: '#5F6368' }}>{sub}</p>}
              </div>
            </div>
          ))}
        </div>

        {/* Action buttons */}
        <div className="flex gap-3 mx-4 mt-4">
          <button
            onClick={onChecklist}
            className="flex-1 flex items-center justify-center gap-2 rounded-2xl"
            style={{ height: 52, background: '#1A73E8', border: 'none', cursor: 'pointer' }}
            aria-label="Avaliar acessibilidade"
          >
            <CheckSquare size={18} color="#FFFFFF" />
            <span style={{ fontSize: 14, fontWeight: 600, color: '#FFFFFF' }}>Avaliar Acessibilidade</span>
          </button>
          <button
            onClick={onPhotos}
            className="flex items-center justify-center rounded-2xl"
            style={{ height: 52, width: 52, background: '#E8F0FE', border: '1.5px solid #1A73E8', cursor: 'pointer' }}
            aria-label="Adicionar fotos"
          >
            <Camera size={20} color="#1A73E8" />
          </button>
        </div>

        {/* Accessibility features */}
        <div className="mx-4 mt-5">
          <p style={{ fontSize: 15, fontWeight: 700, color: '#202124', marginBottom: 10 }}>
            Recursos de Acessibilidade
          </p>

          {presentFeatures.length > 0 && (
            <div className="mb-3">
              <p style={{ fontSize: 12, fontWeight: 600, color: '#34A853', marginBottom: 6, textTransform: 'uppercase', letterSpacing: '0.5px' }}>
                Disponível
              </p>
              <div className="flex flex-wrap gap-2">
                {presentFeatures.map(({ label, emoji }) => (
                  <div
                    key={label}
                    className="flex items-center gap-1.5 rounded-full px-3 py-1.5"
                    style={{ background: '#E6F4EA', border: '1px solid #A8D5B5' }}
                  >
                    <span style={{ fontSize: 13 }}>{emoji}</span>
                    <span style={{ fontSize: 12, fontWeight: 500, color: '#1B5E20' }}>{label}</span>
                  </div>
                ))}
              </div>
            </div>
          )}

          {absentFeatures.length > 0 && (
            <div>
              <p style={{ fontSize: 12, fontWeight: 600, color: '#EA4335', marginBottom: 6, textTransform: 'uppercase', letterSpacing: '0.5px' }}>
                Não disponível
              </p>
              <div className="flex flex-wrap gap-2">
                {absentFeatures.slice(0, 4).map(({ label, emoji }) => (
                  <div
                    key={label}
                    className="flex items-center gap-1.5 rounded-full px-3 py-1.5"
                    style={{ background: '#FCE8E6', border: '1px solid #F5BEBC' }}
                  >
                    <span style={{ fontSize: 13, opacity: 0.5 }}>{emoji}</span>
                    <span style={{ fontSize: 12, fontWeight: 500, color: '#C5221F' }}>{label}</span>
                  </div>
                ))}
              </div>
            </div>
          )}
        </div>

        {/* Reviews */}
        {estReviews.length > 0 && (
          <div className="mx-4 mt-5 mb-6">
            <p style={{ fontSize: 15, fontWeight: 700, color: '#202124', marginBottom: 10 }}>
              Avaliações da comunidade
            </p>
            <div className="flex flex-col gap-3">
              {estReviews.map((review) => {
                const dl = DISABILITY_LABELS[review.disability];
                return (
                  <div
                    key={review.id}
                    className="rounded-2xl p-4"
                    style={{ background: '#FFFFFF', border: '1px solid #E8E8E8' }}
                  >
                    <div className="flex items-start gap-3">
                      <div
                        className="flex items-center justify-center rounded-full flex-shrink-0"
                        style={{ width: 40, height: 40, background: '#E8F0FE' }}
                      >
                        <span style={{ fontSize: 14, fontWeight: 700, color: '#1A73E8' }}>{review.userInitials}</span>
                      </div>
                      <div className="flex-1">
                        <div className="flex items-center justify-between">
                          <p style={{ fontSize: 13, fontWeight: 600, color: '#202124' }}>{review.userName}</p>
                          <span style={{ fontSize: 11, color: '#9AA0A6' }}>{review.date}</span>
                        </div>
                        <div className="flex items-center gap-2 mt-1">
                          <span style={{ fontSize: 11, fontWeight: 600, color: dl.color, background: dl.bg, borderRadius: 8, padding: '1px 7px' }}>
                            {dl.label}
                          </span>
                          <div className="flex items-center gap-0.5">
                            {Array.from({ length: 5 }).map((_, i) => (
                              <Star
                                key={i}
                                size={11}
                                color="#F9AB00"
                                fill={i < Math.round(review.score / 20) ? '#F9AB00' : 'transparent'}
                              />
                            ))}
                          </div>
                        </div>
                        <p style={{ fontSize: 13, color: '#5F6368', marginTop: 6, lineHeight: 1.5 }}>
                          {review.comment}
                        </p>
                      </div>
                    </div>
                  </div>
                );
              })}
            </div>
          </div>
        )}
      </div>
    </div>
  );
}
