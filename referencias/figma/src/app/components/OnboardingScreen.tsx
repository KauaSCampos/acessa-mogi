import { useState } from 'react';
import { ChevronRight, MapPin, Star, Users } from 'lucide-react';
import { motion, AnimatePresence } from 'motion/react';

interface OnboardingScreenProps {
  onFinish: () => void;
}

const slides = [
  {
    icon: MapPin,
    iconColor: '#1A73E8',
    bg: '#E8F0FE',
    circleColor: '#1A73E8',
    title: 'Encontre lugares acessíveis',
    description:
      'Descubra estabelecimentos próximos em Mogi das Cruzes avaliados pela comunidade quanto à acessibilidade.',
    accent: '#1A73E8',
  },
  {
    icon: Star,
    iconColor: '#F9AB00',
    bg: '#FEF7E0',
    circleColor: '#F9AB00',
    title: 'Avalie e contribua',
    description:
      'Use nosso checklist colaborativo para registrar rampa, elevador, banheiro adaptado, Libras e muito mais.',
    accent: '#F9AB00',
  },
  {
    icon: Users,
    iconColor: '#34A853',
    bg: '#E6F4EA',
    circleColor: '#34A853',
    title: 'Comunidade inclusiva',
    description:
      'Juntos tornamos Mogi das Cruzes uma cidade mais acessível. Cada avaliação faz a diferença.',
    accent: '#34A853',
  },
];

export function OnboardingScreen({ onFinish }: OnboardingScreenProps) {
  const [current, setCurrent] = useState(0);
  const slide = slides[current];
  const Icon = slide.icon;
  const isLast = current === slides.length - 1;

  function advance() {
    if (isLast) onFinish();
    else setCurrent((c) => c + 1);
  }

  return (
    <div className="flex flex-col h-full" style={{ background: '#FFFFFF' }}>
      {/* Illustration area */}
      <AnimatePresence mode="wait">
        <motion.div
          key={current}
          initial={{ opacity: 0, x: 40 }}
          animate={{ opacity: 1, x: 0 }}
          exit={{ opacity: 0, x: -40 }}
          transition={{ duration: 0.28 }}
          className="flex-1 flex flex-col items-center justify-center px-8"
          style={{ background: slide.bg }}
        >
          {/* Large illustration circles */}
          <div className="relative flex items-center justify-center" style={{ width: 220, height: 220 }}>
            <div
              className="absolute rounded-full opacity-15"
              style={{ width: 200, height: 200, background: slide.circleColor }}
            />
            <div
              className="absolute rounded-full opacity-25"
              style={{ width: 150, height: 150, background: slide.circleColor }}
            />
            <div
              className="flex items-center justify-center rounded-full"
              style={{ width: 100, height: 100, background: slide.circleColor }}
            >
              <Icon size={52} color="#FFFFFF" strokeWidth={1.5} />
            </div>
          </div>

          {/* Decorative dots */}
          <div className="flex gap-3 mt-8">
            {[0, 1, 2, 3, 4].map((i) => (
              <div
                key={i}
                className="rounded-full"
                style={{
                  width: 8,
                  height: 8,
                  background: slide.circleColor,
                  opacity: 0.15 + i * 0.1,
                }}
              />
            ))}
          </div>
        </motion.div>
      </AnimatePresence>

      {/* Content area */}
      <div className="flex flex-col px-6 pt-8 pb-6" style={{ background: '#FFFFFF' }}>
        <AnimatePresence mode="wait">
          <motion.div
            key={current}
            initial={{ opacity: 0, y: 16 }}
            animate={{ opacity: 1, y: 0 }}
            exit={{ opacity: 0, y: -16 }}
            transition={{ duration: 0.25 }}
          >
            <h1
              className="mb-3"
              style={{ fontSize: 24, fontWeight: 700, color: '#202124', lineHeight: 1.3 }}
            >
              {slide.title}
            </h1>
            <p style={{ fontSize: 16, color: '#5F6368', lineHeight: 1.6 }}>
              {slide.description}
            </p>
          </motion.div>
        </AnimatePresence>

        {/* Progress dots */}
        <div className="flex gap-2 mt-6 mb-6">
          {slides.map((_, i) => (
            <div
              key={i}
              className="rounded-full transition-all"
              style={{
                height: 8,
                width: i === current ? 24 : 8,
                background: i === current ? slide.accent : '#E0E0E0',
              }}
            />
          ))}
        </div>

        {/* Buttons */}
        <div className="flex gap-3">
          {!isLast && (
            <button
              onClick={onFinish}
              className="flex-1"
              style={{
                height: 52,
                background: '#F1F3F4',
                borderRadius: 26,
                fontSize: 16,
                fontWeight: 500,
                color: '#5F6368',
                border: 'none',
                cursor: 'pointer',
              }}
              aria-label="Pular onboarding"
            >
              Pular
            </button>
          )}
          <button
            onClick={advance}
            className="flex items-center justify-center gap-2"
            style={{
              height: 52,
              flex: isLast ? 1 : 1.6,
              background: slide.accent,
              borderRadius: 26,
              fontSize: 16,
              fontWeight: 600,
              color: '#FFFFFF',
              border: 'none',
              cursor: 'pointer',
            }}
            aria-label={isLast ? 'Começar' : 'Próximo'}
          >
            {isLast ? 'Começar' : 'Próximo'}
            {!isLast && <ChevronRight size={20} />}
          </button>
        </div>
      </div>
    </div>
  );
}
