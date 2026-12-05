import { useState } from 'react';
import { ChevronLeft, Camera, ImagePlus, X, Check, Upload } from 'lucide-react';
import { motion } from 'motion/react';
import { establishments } from '../data/mockData';

const PHOTO_TAGS = [
  'Entrada / Rampa', 'Elevador', 'Banheiro', 'Estacionamento',
  'Piso Tátil', 'Corredor', 'Sinalização', 'Outro',
];

const SAMPLE_PHOTOS = [
  { id: 'p1', url: 'https://images.unsplash.com/photo-1617575521317-d2974f3b56d2?w=200&h=200&fit=crop', tag: 'Entrada / Rampa', caption: 'Rampa de acesso principal' },
  { id: 'p2', url: 'https://images.unsplash.com/photo-1571019613454-1cb2f99b2d8b?w=200&h=200&fit=crop', tag: 'Banheiro', caption: 'Banheiro adaptado 2º andar' },
  { id: 'p3', url: 'https://images.unsplash.com/photo-1584438784894-089d6a62b8fa?w=200&h=200&fit=crop', tag: 'Elevador', caption: 'Painel do elevador em braille' },
];

interface PhotoUploadScreenProps {
  establishmentId: string;
  onBack: () => void;
  onSubmit: () => void;
}

export function PhotoUploadScreen({ establishmentId, onBack, onSubmit }: PhotoUploadScreenProps) {
  const est = establishments.find((e) => e.id === establishmentId);
  const [photos, setPhotos] = useState(SAMPLE_PHOTOS);
  const [selectedTag, setSelectedTag] = useState('Entrada / Rampa');
  const [caption, setCaption] = useState('');
  const [submitted, setSubmitted] = useState(false);
  const [showCamera, setShowCamera] = useState(false);

  function removePhoto(id: string) {
    setPhotos((prev) => prev.filter((p) => p.id !== id));
  }

  function addSamplePhoto() {
    const newPhoto = {
      id: `p${Date.now()}`,
      url: `https://images.unsplash.com/photo-1519494026892-80bbd2d6fd0d?w=200&h=200&fit=crop`,
      tag: selectedTag,
      caption: caption || selectedTag,
    };
    setPhotos((prev) => [...prev, newPhoto]);
    setCaption('');
    setShowCamera(false);
  }

  function handleSubmit() {
    setSubmitted(true);
    setTimeout(onSubmit, 2000);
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
          <div className="flex items-center justify-center rounded-full mb-5" style={{ width: 96, height: 96, background: '#E6F4EA' }}>
            <Check size={52} color="#34A853" strokeWidth={3} />
          </div>
          <h2 style={{ fontSize: 22, fontWeight: 700, color: '#202124', marginBottom: 8 }}>Fotos enviadas!</h2>
          <p style={{ fontSize: 15, color: '#5F6368', lineHeight: 1.5 }}>
            {photos.length} foto{photos.length !== 1 ? 's' : ''} adicionada{photos.length !== 1 ? 's' : ''} com sucesso.
          </p>
          <p style={{ fontSize: 13, color: '#34A853', fontWeight: 600, marginTop: 12 }}>
            +{photos.length * 10} pontos conquistados! 📸
          </p>
        </motion.div>
      </div>
    );
  }

  return (
    <div className="flex flex-col h-full" style={{ background: '#F8F9FA' }}>
      {/* Header */}
      <div className="flex-shrink-0 px-4 pt-4 pb-4" style={{ background: '#FFFFFF', boxShadow: '0 1px 4px rgba(0,0,0,0.08)' }}>
        <div className="flex items-center gap-3">
          <button
            onClick={onBack}
            className="flex items-center justify-center rounded-full"
            style={{ width: 40, height: 40, background: '#F1F3F4', border: 'none', cursor: 'pointer' }}
            aria-label="Voltar"
          >
            <ChevronLeft size={22} color="#202124" />
          </button>
          <div>
            <p style={{ fontSize: 11, color: '#5F6368', fontWeight: 500 }}>Adicionar fotos</p>
            <h1 style={{ fontSize: 16, fontWeight: 700, color: '#202124' }}>{est?.name}</h1>
          </div>
        </div>
      </div>

      <div className="flex-1 overflow-y-auto px-4 py-4">
        {/* Camera / Add photo area */}
        <div
          className="rounded-2xl overflow-hidden mb-4"
          style={{ background: '#FFFFFF', border: '1.5px solid #E8E8E8' }}
        >
          {showCamera ? (
            <div>
              {/* Camera viewfinder mock */}
              <div
                className="flex flex-col items-center justify-center"
                style={{ height: 200, background: '#1C1B1F', position: 'relative' }}
              >
                <div
                  style={{
                    position: 'absolute',
                    inset: 20,
                    border: '2px solid rgba(255,255,255,0.4)',
                    borderRadius: 12,
                  }}
                />
                <div
                  style={{
                    position: 'absolute',
                    top: 24, left: 24,
                    width: 20, height: 20,
                    borderTop: '3px solid #FFFFFF',
                    borderLeft: '3px solid #FFFFFF',
                    borderRadius: '4px 0 0 0',
                  }}
                />
                <div
                  style={{
                    position: 'absolute',
                    top: 24, right: 24,
                    width: 20, height: 20,
                    borderTop: '3px solid #FFFFFF',
                    borderRight: '3px solid #FFFFFF',
                    borderRadius: '0 4px 0 0',
                  }}
                />
                <div
                  style={{
                    position: 'absolute',
                    bottom: 24, left: 24,
                    width: 20, height: 20,
                    borderBottom: '3px solid #FFFFFF',
                    borderLeft: '3px solid #FFFFFF',
                    borderRadius: '0 0 0 4px',
                  }}
                />
                <div
                  style={{
                    position: 'absolute',
                    bottom: 24, right: 24,
                    width: 20, height: 20,
                    borderBottom: '3px solid #FFFFFF',
                    borderRight: '3px solid #FFFFFF',
                    borderRadius: '0 0 4px 0',
                  }}
                />
                <Camera size={40} color="rgba(255,255,255,0.4)" />
                <p style={{ color: 'rgba(255,255,255,0.6)', fontSize: 13, marginTop: 8 }}>Mire para o recurso de acessibilidade</p>
              </div>

              <div className="p-4">
                <label style={{ fontSize: 13, fontWeight: 600, color: '#5F6368', display: 'block', marginBottom: 6, textTransform: 'uppercase', letterSpacing: '0.4px' }}>
                  Categoria
                </label>
                <div className="flex flex-wrap gap-2 mb-3">
                  {PHOTO_TAGS.map((tag) => (
                    <button
                      key={tag}
                      onClick={() => setSelectedTag(tag)}
                      style={{
                        height: 30,
                        padding: '0 12px',
                        borderRadius: 15,
                        border: `1.5px solid ${selectedTag === tag ? '#1A73E8' : '#E0E0E0'}`,
                        background: selectedTag === tag ? '#E8F0FE' : '#FFFFFF',
                        fontSize: 12,
                        fontWeight: selectedTag === tag ? 600 : 400,
                        color: selectedTag === tag ? '#1A73E8' : '#5F6368',
                        cursor: 'pointer',
                        fontFamily: 'Roboto, sans-serif',
                      }}
                      aria-pressed={selectedTag === tag}
                    >
                      {tag}
                    </button>
                  ))}
                </div>

                <input
                  type="text"
                  value={caption}
                  onChange={(e) => setCaption(e.target.value)}
                  placeholder="Legenda (opcional)"
                  style={{
                    width: '100%',
                    height: 44,
                    background: '#F1F3F4',
                    border: '1.5px solid transparent',
                    borderRadius: 10,
                    padding: '0 14px',
                    fontSize: 14,
                    color: '#202124',
                    outline: 'none',
                    boxSizing: 'border-box',
                    fontFamily: 'Roboto, sans-serif',
                    marginBottom: 12,
                  }}
                />

                <div className="flex gap-3">
                  <button
                    onClick={() => setShowCamera(false)}
                    style={{ flex: 1, height: 44, background: '#F1F3F4', borderRadius: 22, border: 'none', fontSize: 14, fontWeight: 500, color: '#5F6368', cursor: 'pointer' }}
                  >
                    Cancelar
                  </button>
                  <button
                    onClick={addSamplePhoto}
                    style={{ flex: 1, height: 44, background: '#1A73E8', borderRadius: 22, border: 'none', fontSize: 14, fontWeight: 600, color: '#FFFFFF', cursor: 'pointer' }}
                    aria-label="Usar foto"
                  >
                    Usar foto
                  </button>
                </div>
              </div>
            </div>
          ) : (
            <button
              onClick={() => setShowCamera(true)}
              className="w-full flex flex-col items-center justify-center gap-3 py-8"
              style={{ background: 'none', border: 'none', cursor: 'pointer' }}
              aria-label="Adicionar nova foto"
            >
              <div
                className="flex items-center justify-center rounded-full"
                style={{ width: 64, height: 64, background: '#E8F0FE' }}
              >
                <ImagePlus size={30} color="#1A73E8" />
              </div>
              <div className="text-center">
                <p style={{ fontSize: 15, fontWeight: 600, color: '#202124' }}>Adicionar foto</p>
                <p style={{ fontSize: 13, color: '#5F6368', marginTop: 2 }}>Fotografe rampas, banheiros, elevadores e mais</p>
              </div>
            </button>
          )}
        </div>

        {/* Photo grid */}
        {photos.length > 0 && (
          <div>
            <div className="flex items-center justify-between mb-3">
              <p style={{ fontSize: 15, fontWeight: 700, color: '#202124' }}>
                Fotos adicionadas ({photos.length})
              </p>
            </div>
            <div className="grid grid-cols-2 gap-3">
              {photos.map((photo) => (
                <div key={photo.id} className="relative rounded-xl overflow-hidden" style={{ aspectRatio: '1', background: '#E0E0E0' }}>
                  <img src={photo.url} alt={photo.caption} style={{ width: '100%', height: '100%', objectFit: 'cover' }} />
                  <div
                    style={{
                      position: 'absolute',
                      bottom: 0,
                      left: 0,
                      right: 0,
                      padding: '20px 8px 8px',
                      background: 'linear-gradient(transparent, rgba(0,0,0,0.65))',
                    }}
                  >
                    <span style={{ fontSize: 10, color: '#FFFFFF', fontWeight: 600, background: 'rgba(26,115,232,0.8)', borderRadius: 6, padding: '2px 6px' }}>
                      {photo.tag}
                    </span>
                    <p style={{ fontSize: 10, color: 'rgba(255,255,255,0.85)', marginTop: 2, lineHeight: 1.3 }}>{photo.caption}</p>
                  </div>
                  <button
                    onClick={() => removePhoto(photo.id)}
                    className="absolute top-2 right-2 flex items-center justify-center rounded-full"
                    style={{ width: 28, height: 28, background: 'rgba(0,0,0,0.5)', border: 'none', cursor: 'pointer' }}
                    aria-label={`Remover foto ${photo.caption}`}
                  >
                    <X size={14} color="#FFFFFF" />
                  </button>
                </div>
              ))}
            </div>
          </div>
        )}
      </div>

      {/* Submit */}
      <div className="flex-shrink-0 px-4 pb-4 pt-3" style={{ background: '#FFFFFF', borderTop: '1px solid #E0E0E0' }}>
        <button
          onClick={handleSubmit}
          disabled={photos.length === 0}
          className="w-full flex items-center justify-center gap-2 rounded-2xl"
          style={{
            height: 56,
            background: photos.length === 0 ? '#E0E0E0' : '#1A73E8',
            border: 'none',
            cursor: photos.length === 0 ? 'not-allowed' : 'pointer',
          }}
          aria-label="Enviar fotos"
        >
          <Upload size={18} color={photos.length === 0 ? '#9AA0A6' : '#FFFFFF'} />
          <span style={{ fontSize: 16, fontWeight: 600, color: photos.length === 0 ? '#9AA0A6' : '#FFFFFF' }}>
            Enviar {photos.length > 0 ? `${photos.length} foto${photos.length !== 1 ? 's' : ''}` : 'fotos'}
          </span>
        </button>
      </div>
    </div>
  );
}
