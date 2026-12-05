import { useState } from 'react';
import { ChevronLeft, ChevronDown, ChevronUp, Check, Send } from 'lucide-react';
import { DoorOpen, MoveHorizontal, Bath, MessageSquare, Headphones } from 'lucide-react';
import { motion, AnimatePresence } from 'motion/react';
import { establishments, CHECKLIST_SECTIONS, getScoreColor, getScoreLabel } from '../data/mockData';

const SECTION_ICONS: Record<string, React.FC<any>> = {
  DoorOpen, MoveHorizontal, Bath, MessageSquare, Headphones,
};

interface ChecklistScreenProps {
  establishmentId: string;
  onBack: () => void;
  onSubmit: () => void;
}

export function ChecklistScreen({ establishmentId, onBack, onSubmit }: ChecklistScreenProps) {
  const est = establishments.find((e) => e.id === establishmentId);
  const [checked, setChecked] = useState<Set<string>>(new Set());
  const [expanded, setExpanded] = useState<Set<string>>(new Set(['access']));
  const [submitted, setSubmitted] = useState(false);
  const [note, setNote] = useState('');

  const allItems = CHECKLIST_SECTIONS.flatMap((s) => s.items);
  const totalItems = allItems.length;
  const score = totalItems > 0 ? Math.round((checked.size / totalItems) * 100) : 0;
  const scoreColor = getScoreColor(score);
  const scoreInfo = getScoreLabel(score);

  function toggleItem(itemId: string) {
    setChecked((prev) => {
      const next = new Set(prev);
      if (next.has(itemId)) next.delete(itemId);
      else next.add(itemId);
      return next;
    });
  }

  function toggleSection(sectionId: string) {
    setExpanded((prev) => {
      const next = new Set(prev);
      if (next.has(sectionId)) next.delete(sectionId);
      else next.add(sectionId);
      return next;
    });
  }

  function handleSubmit() {
    setSubmitted(true);
    setTimeout(() => {
      onSubmit();
    }, 2200);
  }

  if (submitted) {
    return (
      <div className="flex flex-col h-full items-center justify-center px-6" style={{ background: '#FFFFFF' }}>
        <motion.div
          initial={{ scale: 0 }}
          animate={{ scale: 1 }}
          transition={{ type: 'spring', stiffness: 300, damping: 20 }}
          className="flex flex-col items-center text-center"
        >
          <div
            className="flex items-center justify-center rounded-full mb-5"
            style={{ width: 96, height: 96, background: '#E6F4EA' }}
          >
            <Check size={52} color="#34A853" strokeWidth={3} />
          </div>
          <h2 style={{ fontSize: 22, fontWeight: 700, color: '#202124', marginBottom: 8 }}>
            Avaliação enviada!
          </h2>
          <p style={{ fontSize: 15, color: '#5F6368', lineHeight: 1.5, marginBottom: 12 }}>
            Obrigado por contribuir com a comunidade. Sua avaliação ajuda outras pessoas a se planejar.
          </p>
          <div
            className="flex items-center justify-center rounded-2xl px-6 py-3"
            style={{ background: scoreInfo.bg, border: `2px solid ${scoreColor}` }}
          >
            <span style={{ fontSize: 18, fontWeight: 800, color: scoreColor, marginRight: 8 }}>
              {score}%
            </span>
            <span style={{ fontSize: 14, fontWeight: 600, color: scoreInfo.color }}>
              {scoreInfo.label}
            </span>
          </div>
          <p style={{ fontSize: 13, color: '#34A853', fontWeight: 600, marginTop: 12 }}>+50 pontos conquistados! ⭐</p>
        </motion.div>
      </div>
    );
  }

  return (
    <div className="flex flex-col h-full" style={{ background: '#F8F9FA' }}>
      {/* Header */}
      <div
        className="flex-shrink-0 px-4 pt-4 pb-4"
        style={{ background: '#FFFFFF', boxShadow: '0 1px 4px rgba(0,0,0,0.08)' }}
      >
        <div className="flex items-center gap-3 mb-4">
          <button
            onClick={onBack}
            className="flex items-center justify-center rounded-full"
            style={{ width: 40, height: 40, background: '#F1F3F4', border: 'none', cursor: 'pointer' }}
            aria-label="Voltar"
          >
            <ChevronLeft size={22} color="#202124" />
          </button>
          <div className="flex-1">
            <p style={{ fontSize: 11, color: '#5F6368', fontWeight: 500 }}>Avaliando</p>
            <h1 style={{ fontSize: 16, fontWeight: 700, color: '#202124', lineHeight: 1.2 }}>
              {est?.name}
            </h1>
          </div>
        </div>

        {/* Live score */}
        <div
          className="flex items-center gap-4 rounded-2xl p-4"
          style={{ background: scoreInfo.bg }}
        >
          <div
            className="flex flex-col items-center justify-center rounded-full flex-shrink-0"
            style={{ width: 64, height: 64, background: '#FFFFFF', border: `3px solid ${scoreColor}` }}
          >
            <motion.span
              key={score}
              initial={{ scale: 1.3, opacity: 0 }}
              animate={{ scale: 1, opacity: 1 }}
              style={{ fontSize: 20, fontWeight: 800, color: scoreColor, lineHeight: 1 }}
            >
              {score}
            </motion.span>
            <span style={{ fontSize: 8, color: scoreColor, fontWeight: 500 }}>/ 100</span>
          </div>
          <div className="flex-1">
            <p style={{ fontSize: 14, fontWeight: 700, color: scoreInfo.color }}>{scoreInfo.label}</p>
            <div style={{ height: 6, background: 'rgba(0,0,0,0.08)', borderRadius: 3, marginTop: 6, overflow: 'hidden' }}>
              <motion.div
                style={{ height: '100%', background: scoreColor, borderRadius: 3 }}
                animate={{ width: `${score}%` }}
                transition={{ duration: 0.4 }}
              />
            </div>
            <p style={{ fontSize: 12, color: '#5F6368', marginTop: 4 }}>
              {checked.size} de {totalItems} itens marcados
            </p>
          </div>
        </div>
      </div>

      {/* Checklist sections */}
      <div className="flex-1 overflow-y-auto px-4 py-4 flex flex-col gap-3">
        {CHECKLIST_SECTIONS.map((section) => {
          const IconComp = SECTION_ICONS[section.icon];
          const isExpanded = expanded.has(section.id);
          const sectionChecked = section.items.filter((item) => checked.has(item.id)).length;
          const sectionTotal = section.items.length;

          return (
            <div
              key={section.id}
              className="rounded-2xl overflow-hidden"
              style={{ background: '#FFFFFF', border: '1.5px solid #E8E8E8' }}
            >
              {/* Section header */}
              <button
                onClick={() => toggleSection(section.id)}
                className="w-full flex items-center gap-3 px-4 py-3"
                style={{ background: 'none', border: 'none', cursor: 'pointer', textAlign: 'left' }}
                aria-expanded={isExpanded}
              >
                <div
                  className="flex items-center justify-center rounded-xl flex-shrink-0"
                  style={{ width: 38, height: 38, background: `${section.color}18` }}
                >
                  {IconComp && <IconComp size={19} color={section.color} strokeWidth={2} />}
                </div>
                <div className="flex-1">
                  <p style={{ fontSize: 14, fontWeight: 600, color: '#202124' }}>{section.title}</p>
                  <p style={{ fontSize: 11, color: '#9AA0A6' }}>
                    {sectionChecked}/{sectionTotal} confirmados
                  </p>
                </div>
                <div className="flex items-center gap-2">
                  <div
                    className="rounded-full"
                    style={{
                      width: 28,
                      height: 6,
                      background: '#F1F3F4',
                      overflow: 'hidden',
                    }}
                  >
                    <div
                      style={{
                        height: '100%',
                        width: `${sectionTotal > 0 ? (sectionChecked / sectionTotal) * 100 : 0}%`,
                        background: section.color,
                        borderRadius: 3,
                      }}
                    />
                  </div>
                  {isExpanded ? <ChevronUp size={18} color="#9AA0A6" /> : <ChevronDown size={18} color="#9AA0A6" />}
                </div>
              </button>

              <AnimatePresence>
                {isExpanded && (
                  <motion.div
                    initial={{ height: 0, opacity: 0 }}
                    animate={{ height: 'auto', opacity: 1 }}
                    exit={{ height: 0, opacity: 0 }}
                    transition={{ duration: 0.22 }}
                    style={{ overflow: 'hidden' }}
                  >
                    <div style={{ borderTop: '1px solid #F1F3F4' }}>
                      {section.items.map((item, idx) => {
                        const isChecked = checked.has(item.id);
                        return (
                          <button
                            key={item.id}
                            onClick={() => toggleItem(item.id)}
                            className="w-full flex items-center gap-3 px-4"
                            style={{
                              minHeight: 52,
                              background: isChecked ? `${section.color}08` : 'transparent',
                              border: 'none',
                              borderBottom: idx < section.items.length - 1 ? '1px solid #F5F5F5' : 'none',
                              cursor: 'pointer',
                              textAlign: 'left',
                            }}
                            aria-checked={isChecked}
                            role="checkbox"
                            aria-label={item.label}
                          >
                            {/* Checkbox */}
                            <div
                              className="flex items-center justify-center rounded-lg flex-shrink-0"
                              style={{
                                width: 26,
                                height: 26,
                                background: isChecked ? section.color : '#FFFFFF',
                                border: `2px solid ${isChecked ? section.color : '#BDC1C6'}`,
                                transition: 'all 0.15s',
                              }}
                            >
                              {isChecked && <Check size={14} color="#FFFFFF" strokeWidth={3} />}
                            </div>
                            <span style={{ fontSize: 14, color: '#202124', flex: 1, lineHeight: 1.4 }}>
                              {item.label}
                            </span>
                          </button>
                        );
                      })}
                    </div>
                  </motion.div>
                )}
              </AnimatePresence>
            </div>
          );
        })}

        {/* Observation field */}
        <div className="rounded-2xl p-4" style={{ background: '#FFFFFF', border: '1.5px solid #E8E8E8' }}>
          <label
            htmlFor="obs-field"
            style={{ fontSize: 13, fontWeight: 600, color: '#5F6368', display: 'block', marginBottom: 8 }}
          >
            OBSERVAÇÕES ADICIONAIS
          </label>
          <textarea
            id="obs-field"
            value={note}
            onChange={(e) => setNote(e.target.value)}
            placeholder="Descreva sua experiência de acessibilidade neste local..."
            rows={3}
            style={{
              width: '100%',
              background: '#F8F9FA',
              border: '1.5px solid #E0E0E0',
              borderRadius: 12,
              padding: 12,
              fontSize: 14,
              color: '#202124',
              fontFamily: 'Roboto, sans-serif',
              outline: 'none',
              resize: 'none',
              boxSizing: 'border-box',
            }}
          />
        </div>
      </div>

      {/* Submit button */}
      <div className="flex-shrink-0 px-4 pb-4 pt-3" style={{ background: '#FFFFFF', borderTop: '1px solid #E0E0E0' }}>
        <button
          onClick={handleSubmit}
          disabled={checked.size === 0}
          className="w-full flex items-center justify-center gap-2 rounded-2xl"
          style={{
            height: 56,
            background: checked.size === 0 ? '#E0E0E0' : '#1A73E8',
            border: 'none',
            cursor: checked.size === 0 ? 'not-allowed' : 'pointer',
          }}
          aria-label="Enviar avaliação"
        >
          <Send size={18} color={checked.size === 0 ? '#9AA0A6' : '#FFFFFF'} />
          <span style={{ fontSize: 16, fontWeight: 600, color: checked.size === 0 ? '#9AA0A6' : '#FFFFFF' }}>
            Enviar Avaliação {checked.size > 0 && `(${score}%)`}
          </span>
        </button>
      </div>
    </div>
  );
}
