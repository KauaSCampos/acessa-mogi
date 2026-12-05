import { useState } from 'react';
import { Accessibility, Eye, Ear, Check, ChevronRight } from 'lucide-react';
import { motion } from 'motion/react';
import { DISABILITY_TYPES, DisabilityType } from '../data/mockData';

const ICONS: Record<string, React.FC<{ size: number; color: string; strokeWidth: number }>> = {
  Accessibility,
  Eye,
  Ear,
};

interface ProfileSetupScreenProps {
  onFinish: (disabilities: DisabilityType[]) => void;
}

export function ProfileSetupScreen({ onFinish }: ProfileSetupScreenProps) {
  const [selected, setSelected] = useState<DisabilityType[]>([]);
  const [name, setName] = useState('');
  const [step, setStep] = useState<'name' | 'disability'>('name');

  function toggleDisability(id: DisabilityType) {
    setSelected((prev) =>
      prev.includes(id) ? prev.filter((d) => d !== id) : [...prev, id]
    );
  }

  function handleContinue() {
    if (step === 'name') {
      setStep('disability');
    } else {
      onFinish(selected);
    }
  }

  return (
    <div className="flex flex-col h-full" style={{ background: '#FFFFFF' }}>
      {/* Header */}
      <div
        className="px-6 pt-4 pb-6"
        style={{ background: 'linear-gradient(135deg, #1A73E8, #1557B0)' }}
      >
        <div className="flex items-center gap-3 mb-2">
          <div
            className="flex items-center justify-center rounded-full"
            style={{ width: 40, height: 40, background: 'rgba(255,255,255,0.2)' }}
          >
            <span style={{ fontSize: 20 }}>♿</span>
          </div>
          <span style={{ fontSize: 16, fontWeight: 600, color: '#FFFFFF' }}>AcessaMogi</span>
        </div>
        <h1 style={{ fontSize: 22, fontWeight: 700, color: '#FFFFFF', lineHeight: 1.3, marginTop: 8 }}>
          {step === 'name' ? 'Olá! Vamos nos conhecer' : 'Seu perfil de acessibilidade'}
        </h1>
        <p style={{ fontSize: 14, color: 'rgba(255,255,255,0.85)', marginTop: 4 }}>
          {step === 'name'
            ? 'Essas informações personalizam sua experiência'
            : 'Selecione todas as opções que se aplicam a você'}
        </p>

        {/* Step indicators */}
        <div className="flex gap-2 mt-4">
          {(['name', 'disability'] as const).map((s) => (
            <div
              key={s}
              className="h-1 flex-1 rounded-full"
              style={{ background: step === s || (s === 'name' && step === 'disability') ? '#FFFFFF' : 'rgba(255,255,255,0.3)' }}
            />
          ))}
        </div>
      </div>

      <div className="flex-1 overflow-y-auto px-6 py-6">
        {step === 'name' ? (
          <motion.div
            initial={{ opacity: 0, x: 30 }}
            animate={{ opacity: 1, x: 0 }}
            transition={{ duration: 0.25 }}
          >
            <label
              htmlFor="name-input"
              style={{ fontSize: 14, fontWeight: 500, color: '#5F6368', display: 'block', marginBottom: 8 }}
            >
              COMO DEVEMOS TE CHAMAR?
            </label>
            <input
              id="name-input"
              type="text"
              value={name}
              onChange={(e) => setName(e.target.value)}
              placeholder="Seu nome"
              autoFocus
              style={{
                width: '100%',
                height: 56,
                background: '#F1F3F4',
                border: '2px solid transparent',
                borderRadius: 12,
                padding: '0 16px',
                fontSize: 16,
                color: '#202124',
                outline: 'none',
                boxSizing: 'border-box',
              }}
              onFocus={(e) => { e.target.style.borderColor = '#1A73E8'; e.target.style.background = '#FFFFFF'; }}
              onBlur={(e) => { e.target.style.borderColor = 'transparent'; e.target.style.background = '#F1F3F4'; }}
            />

            <div
              className="mt-6 p-4 rounded-2xl flex gap-3"
              style={{ background: '#E8F0FE' }}
            >
              <span style={{ fontSize: 20 }}>🔒</span>
              <p style={{ fontSize: 13, color: '#1557B0', lineHeight: 1.5 }}>
                Suas informações de acessibilidade são privadas e usadas apenas para personalizar sua experiência no app.
              </p>
            </div>
          </motion.div>
        ) : (
          <motion.div
            initial={{ opacity: 0, x: 30 }}
            animate={{ opacity: 1, x: 0 }}
            transition={{ duration: 0.25 }}
          >
            <div className="flex flex-col gap-4">
              {DISABILITY_TYPES.map((dt) => {
                const IconComp = ICONS[dt.icon];
                const isSelected = selected.includes(dt.id);
                return (
                  <button
                    key={dt.id}
                    onClick={() => toggleDisability(dt.id)}
                    className="flex items-center gap-4 text-left transition-all"
                    style={{
                      background: isSelected ? dt.bgColor : '#F8F9FA',
                      border: `2px solid ${isSelected ? dt.color : '#E0E0E0'}`,
                      borderRadius: 16,
                      padding: '16px',
                      cursor: 'pointer',
                      minHeight: 80,
                    }}
                    aria-pressed={isSelected}
                    aria-label={`Selecionar ${dt.label}`}
                  >
                    <div
                      className="flex items-center justify-center rounded-full flex-shrink-0"
                      style={{ width: 52, height: 52, background: isSelected ? dt.color : '#E0E0E0' }}
                    >
                      <IconComp size={26} color={isSelected ? '#FFFFFF' : '#5F6368'} strokeWidth={1.8} />
                    </div>
                    <div className="flex-1">
                      <p style={{ fontSize: 16, fontWeight: 600, color: '#202124', marginBottom: 2 }}>
                        {dt.label}
                      </p>
                      <p style={{ fontSize: 13, color: '#5F6368', lineHeight: 1.4 }}>
                        {dt.description}
                      </p>
                    </div>
                    <div
                      className="flex items-center justify-center rounded-full flex-shrink-0"
                      style={{
                        width: 28,
                        height: 28,
                        background: isSelected ? dt.color : '#FFFFFF',
                        border: `2px solid ${isSelected ? dt.color : '#BDC1C6'}`,
                      }}
                    >
                      {isSelected && <Check size={16} color="#FFFFFF" strokeWidth={3} />}
                    </div>
                  </button>
                );
              })}
            </div>

            <p className="mt-4 text-center" style={{ fontSize: 13, color: '#5F6368' }}>
              Você pode alterar isso depois no seu perfil
            </p>
          </motion.div>
        )}
      </div>

      {/* Bottom action */}
      <div className="px-6 pb-6 pt-4" style={{ background: '#FFFFFF', borderTop: '1px solid #E0E0E0' }}>
        <button
          onClick={handleContinue}
          disabled={step === 'name' && name.trim().length === 0}
          className="w-full flex items-center justify-center gap-2"
          style={{
            height: 56,
            background: step === 'name' && name.trim().length === 0 ? '#E0E0E0' : '#1A73E8',
            borderRadius: 28,
            fontSize: 16,
            fontWeight: 600,
            color: step === 'name' && name.trim().length === 0 ? '#9AA0A6' : '#FFFFFF',
            border: 'none',
            cursor: step === 'name' && name.trim().length === 0 ? 'not-allowed' : 'pointer',
          }}
          aria-label={step === 'disability' ? 'Concluir cadastro' : 'Próximo passo'}
        >
          {step === 'disability' ? 'Concluir cadastro' : 'Próximo'}
          <ChevronRight size={20} />
        </button>
      </div>
    </div>
  );
}
