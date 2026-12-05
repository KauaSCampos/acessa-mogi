import { useState } from 'react';
import { AnimatePresence, motion } from 'motion/react';
import { MobileFrame } from './components/MobileFrame';
import { OnboardingScreen } from './components/OnboardingScreen';
import { ProfileSetupScreen } from './components/ProfileSetupScreen';
import { MapHomeScreen } from './components/MapHomeScreen';
import { SearchScreen } from './components/SearchScreen';
import { EstablishmentDetail } from './components/EstablishmentDetail';
import { ChecklistScreen } from './components/ChecklistScreen';
import { PhotoUploadScreen } from './components/PhotoUploadScreen';
import { HistoryScreen } from './components/HistoryScreen';
import { ProfileScreen } from './components/ProfileScreen';
import { BottomNavBar, TabId } from './components/BottomNavBar';
import { DisabilityType } from './data/mockData';

type AppStage = 'onboarding' | 'profile-setup' | 'main';

type SubScreen =
  | { type: 'tab' }
  | { type: 'establishment'; id: string }
  | { type: 'checklist'; id: string }
  | { type: 'photos'; id: string };

export default function App() {
  const [stage, setStage] = useState<AppStage>('onboarding');
  const [activeTab, setActiveTab] = useState<TabId>('map');
  const [subScreen, setSubScreen] = useState<SubScreen>({ type: 'tab' });
  const [disabilities, setDisabilities] = useState<DisabilityType[]>([]);

  function handleOnboardingFinish() {
    setStage('profile-setup');
  }

  function handleProfileFinish(selected: DisabilityType[]) {
    setDisabilities(selected);
    setStage('main');
  }

  function openEstablishment(id: string) {
    setSubScreen({ type: 'establishment', id });
  }

  function openChecklist(id: string) {
    setSubScreen({ type: 'checklist', id });
  }

  function openPhotos(id: string) {
    setSubScreen({ type: 'photos', id });
  }

  function goBackToEstablishment(id: string) {
    setSubScreen({ type: 'establishment', id });
  }

  function goBackToTab() {
    setSubScreen({ type: 'tab' });
  }

  function handleTabChange(tab: TabId) {
    setActiveTab(tab);
    setSubScreen({ type: 'tab' });
  }

  const showBottomNav = stage === 'main' && subScreen.type === 'tab';

  return (
    <MobileFrame>
      <AnimatePresence mode="wait">
        {stage === 'onboarding' && (
          <motion.div
            key="onboarding"
            className="flex-1 flex flex-col overflow-hidden"
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            transition={{ duration: 0.2 }}
          >
            <OnboardingScreen onFinish={handleOnboardingFinish} />
          </motion.div>
        )}

        {stage === 'profile-setup' && (
          <motion.div
            key="profile-setup"
            className="flex-1 flex flex-col overflow-hidden"
            initial={{ x: '100%' }}
            animate={{ x: 0 }}
            exit={{ x: '-30%', opacity: 0 }}
            transition={{ duration: 0.3, ease: 'easeInOut' }}
          >
            <ProfileSetupScreen onFinish={handleProfileFinish} />
          </motion.div>
        )}

        {stage === 'main' && (
          <motion.div
            key="main"
            className="flex-1 flex flex-col overflow-hidden"
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            transition={{ duration: 0.25 }}
          >
            {/* Sub-screen routing */}
            <div className="flex-1 relative overflow-hidden">
              <AnimatePresence mode="wait">
                {/* Establishment detail */}
                {subScreen.type === 'establishment' && (
                  <motion.div
                    key={`est-${subScreen.id}`}
                    className="absolute inset-0"
                    initial={{ x: '100%' }}
                    animate={{ x: 0 }}
                    exit={{ x: '100%' }}
                    transition={{ duration: 0.28, ease: 'easeInOut' }}
                  >
                    <div className="h-full overflow-y-auto">
                      <EstablishmentDetail
                        id={subScreen.id}
                        onBack={goBackToTab}
                        onChecklist={() => openChecklist(subScreen.id)}
                        onPhotos={() => openPhotos(subScreen.id)}
                      />
                    </div>
                  </motion.div>
                )}

                {/* Checklist */}
                {subScreen.type === 'checklist' && (
                  <motion.div
                    key={`checklist-${subScreen.id}`}
                    className="absolute inset-0"
                    initial={{ x: '100%' }}
                    animate={{ x: 0 }}
                    exit={{ x: '100%' }}
                    transition={{ duration: 0.28, ease: 'easeInOut' }}
                  >
                    <ChecklistScreen
                      establishmentId={subScreen.id}
                      onBack={() => goBackToEstablishment(subScreen.id)}
                      onSubmit={() => goBackToEstablishment(subScreen.id)}
                    />
                  </motion.div>
                )}

                {/* Photos */}
                {subScreen.type === 'photos' && (
                  <motion.div
                    key={`photos-${subScreen.id}`}
                    className="absolute inset-0"
                    initial={{ x: '100%' }}
                    animate={{ x: 0 }}
                    exit={{ x: '100%' }}
                    transition={{ duration: 0.28, ease: 'easeInOut' }}
                  >
                    <PhotoUploadScreen
                      establishmentId={subScreen.id}
                      onBack={() => goBackToEstablishment(subScreen.id)}
                      onSubmit={() => goBackToEstablishment(subScreen.id)}
                    />
                  </motion.div>
                )}

                {/* Main tabs */}
                {subScreen.type === 'tab' && (
                  <motion.div
                    key={`tab-${activeTab}`}
                    className="absolute inset-0"
                    initial={{ opacity: 0 }}
                    animate={{ opacity: 1 }}
                    exit={{ opacity: 0 }}
                    transition={{ duration: 0.18 }}
                  >
                    {activeTab === 'map' && (
                      <MapHomeScreen onEstablishmentSelect={openEstablishment} />
                    )}
                    {activeTab === 'search' && (
                      <SearchScreen onEstablishmentSelect={openEstablishment} />
                    )}
                    {activeTab === 'history' && <HistoryScreen />}
                    {activeTab === 'profile' && <ProfileScreen />}
                  </motion.div>
                )}
              </AnimatePresence>
            </div>

            {/* Bottom navigation */}
            <AnimatePresence>
              {showBottomNav && (
                <motion.div
                  key="bottom-nav"
                  initial={{ y: 80 }}
                  animate={{ y: 0 }}
                  exit={{ y: 80 }}
                  transition={{ duration: 0.22 }}
                  className="flex-shrink-0"
                >
                  <BottomNavBar active={activeTab} onChange={handleTabChange} />
                </motion.div>
              )}
            </AnimatePresence>
          </motion.div>
        )}
      </AnimatePresence>
    </MobileFrame>
  );
}
