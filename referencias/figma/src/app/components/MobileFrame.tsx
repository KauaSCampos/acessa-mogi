import { ReactNode } from 'react';
import { Battery, Signal, Wifi } from 'lucide-react';

interface MobileFrameProps {
  children: ReactNode;
}

export function MobileFrame({ children }: MobileFrameProps) {
  return (
    <div className="min-h-screen flex items-center justify-center"
      style={{ background: 'linear-gradient(135deg, #1A73E8 0%, #0D47A1 50%, #1B5E20 100%)' }}>
      <div
        className="relative flex flex-col overflow-hidden shadow-2xl"
        style={{
          width: 390,
          height: 844,
          borderRadius: 50,
          background: '#FFFFFF',
          border: '8px solid #1C1B1F',
          boxShadow: '0 40px 80px rgba(0,0,0,0.5), inset 0 0 0 2px #333',
        }}
      >
        {/* Notch */}
        <div
          className="absolute top-0 left-1/2 -translate-x-1/2 z-50"
          style={{ width: 120, height: 32, background: '#1C1B1F', borderBottomLeftRadius: 16, borderBottomRightRadius: 16 }}
        />

        {/* Status bar */}
        <div
          className="flex items-center justify-between px-6 flex-shrink-0 z-40"
          style={{ height: 44, paddingTop: 8, background: 'transparent' }}
          aria-hidden="true"
        >
          <span style={{ fontSize: 14, fontWeight: 600, color: '#1C1B1F', fontFamily: 'Roboto' }}>9:41</span>
          <div className="flex items-center gap-1" style={{ marginRight: 4 }}>
            <Signal size={14} color="#1C1B1F" />
            <Wifi size={14} color="#1C1B1F" />
            <Battery size={14} color="#1C1B1F" />
          </div>
        </div>

        {/* Screen content */}
        <div className="flex-1 flex flex-col overflow-hidden" style={{ background: '#F8F9FA' }}>
          {children}
        </div>

        {/* Home indicator */}
        <div
          className="flex-shrink-0 flex items-center justify-center pb-2"
          style={{ height: 32, background: '#FFFFFF' }}
          aria-hidden="true"
        >
          <div style={{ width: 130, height: 5, background: '#1C1B1F', borderRadius: 3, opacity: 0.3 }} />
        </div>
      </div>
    </div>
  );
}
