export type DisabilityType = 'motor' | 'visual' | 'auditory';
export type Category = 'shopping' | 'health' | 'food' | 'bank' | 'pharmacy' | 'education' | 'government';

export const DISABILITY_TYPES = [
  {
    id: 'motor' as DisabilityType,
    label: 'Deficiência Motora',
    description: 'Cadeira de rodas, muletas ou mobilidade reduzida',
    icon: 'Accessibility',
    color: '#1A73E8',
    bgColor: '#E8F0FE',
  },
  {
    id: 'visual' as DisabilityType,
    label: 'Deficiência Visual',
    description: 'Baixa visão ou cegueira total',
    icon: 'Eye',
    color: '#34A853',
    bgColor: '#E6F4EA',
  },
  {
    id: 'auditory' as DisabilityType,
    label: 'Deficiência Auditiva',
    description: 'Perda auditiva parcial, total ou usuário de Libras',
    icon: 'Ear',
    color: '#F9AB00',
    bgColor: '#FEF7E0',
  },
];

export const CATEGORIES = [
  { id: 'all', label: 'Todos', color: '#5F6368', bgColor: '#F1F3F4', icon: 'LayoutGrid' },
  { id: 'food', label: 'Alimentação', color: '#EA4335', bgColor: '#FCE8E6', icon: 'Utensils' },
  { id: 'health', label: 'Saúde', color: '#1A73E8', bgColor: '#E8F0FE', icon: 'HeartPulse' },
  { id: 'shopping', label: 'Compras', color: '#9334E6', bgColor: '#F3E8FD', icon: 'ShoppingBag' },
  { id: 'bank', label: 'Banco', color: '#1967D2', bgColor: '#D2E3FC', icon: 'Landmark' },
  { id: 'pharmacy', label: 'Farmácia', color: '#34A853', bgColor: '#E6F4EA', icon: 'Pill' },
  { id: 'education', label: 'Educação', color: '#F9AB00', bgColor: '#FEF7E0', icon: 'GraduationCap' },
  { id: 'government', label: 'Serviços', color: '#00897B', bgColor: '#E0F2F1', icon: 'Building2' },
];

export interface AccessibilityFeatures {
  ramp: boolean;
  elevator: boolean;
  accessibleBathroom: boolean;
  accessibleParking: boolean;
  tactileFloor: boolean;
  wideEntrance: boolean;
  braille: boolean;
  libras: boolean;
  audioDescription: boolean;
  inductionLoop: boolean;
  visualAlert: boolean;
  noStairs: boolean;
}

export interface Establishment {
  id: string;
  name: string;
  category: Category;
  categoryLabel: string;
  address: string;
  neighborhood: string;
  distance: string;
  score: number;
  totalRatings: number;
  isVerified: boolean;
  features: AccessibilityFeatures;
  mapPos: { x: number; y: number };
  photoUrl: string;
  hours: string;
  phone: string;
  description: string;
}

export const establishments: Establishment[] = [
  {
    id: '1',
    name: 'Shopping Mogi',
    category: 'shopping',
    categoryLabel: 'Shopping',
    address: 'Av. V. N. Y. Guimarães, 1001',
    neighborhood: 'Centro',
    distance: '1,2 km',
    score: 88,
    totalRatings: 312,
    isVerified: true,
    features: {
      ramp: true, elevator: true, accessibleBathroom: true, accessibleParking: true,
      tactileFloor: true, wideEntrance: true, braille: false, libras: false,
      audioDescription: false, inductionLoop: false, visualAlert: true, noStairs: false,
    },
    mapPos: { x: 248, y: 98 },
    photoUrl: 'https://images.unsplash.com/photo-1555396273-367ea4eb4db5?w=600&h=300&fit=crop&auto=format',
    hours: 'Seg–Dom 10h–22h',
    phone: '(11) 4728-1234',
    description: 'Shopping center com ampla infraestrutura de acessibilidade, incluindo rampas, elevadores e vagas exclusivas.',
  },
  {
    id: '2',
    name: 'Hospital das Clínicas',
    category: 'health',
    categoryLabel: 'Saúde',
    address: 'R. Voluntários da Pátria, 330',
    neighborhood: 'Vila Moraes',
    distance: '2,1 km',
    score: 74,
    totalRatings: 189,
    isVerified: true,
    features: {
      ramp: true, elevator: true, accessibleBathroom: true, accessibleParking: true,
      tactileFloor: false, wideEntrance: true, braille: false, libras: true,
      audioDescription: false, inductionLoop: false, visualAlert: false, noStairs: false,
    },
    mapPos: { x: 88, y: 182 },
    photoUrl: 'https://images.unsplash.com/photo-1519494026892-80bbd2d6fd0d?w=600&h=300&fit=crop&auto=format',
    hours: '24 horas',
    phone: '(11) 4798-5000',
    description: 'Hospital público com intérprete de Libras disponível na recepção e vagas de estacionamento acessíveis.',
  },
  {
    id: '3',
    name: 'Restaurante Sabor & Arte',
    category: 'food',
    categoryLabel: 'Alimentação',
    address: 'Av. Francisco Rodrigues Filho, 500',
    neighborhood: 'Jardim Armênia',
    distance: '800 m',
    score: 48,
    totalRatings: 76,
    isVerified: false,
    features: {
      ramp: false, elevator: false, accessibleBathroom: false, accessibleParking: false,
      tactileFloor: false, wideEntrance: true, braille: false, libras: false,
      audioDescription: false, inductionLoop: false, visualAlert: false, noStairs: false,
    },
    mapPos: { x: 162, y: 148 },
    photoUrl: 'https://images.unsplash.com/photo-1517248135467-4c7edcad34c4?w=600&h=300&fit=crop&auto=format',
    hours: 'Ter–Dom 11h–15h e 18h–22h',
    phone: '(11) 4726-3456',
    description: 'Restaurante com culinária regional. Entrada sem rampa e banheiro não adaptado.',
  },
  {
    id: '4',
    name: 'Banco do Brasil',
    category: 'bank',
    categoryLabel: 'Banco',
    address: 'Av. Cândido Xavier, 1200',
    neighborhood: 'Centro',
    distance: '650 m',
    score: 91,
    totalRatings: 445,
    isVerified: true,
    features: {
      ramp: true, elevator: true, accessibleBathroom: true, accessibleParking: true,
      tactileFloor: true, wideEntrance: true, braille: true, libras: false,
      audioDescription: true, inductionLoop: false, visualAlert: false, noStairs: true,
    },
    mapPos: { x: 288, y: 172 },
    photoUrl: 'https://images.unsplash.com/photo-1486325212027-8081e485255e?w=600&h=300&fit=crop&auto=format',
    hours: 'Seg–Sex 9h–15h',
    phone: '(11) 4728-7890',
    description: 'Agência com caixas eletrônicos acessíveis, piso tátil completo e cardápios em Braille.',
  },
  {
    id: '5',
    name: 'Farmácia São João',
    category: 'pharmacy',
    categoryLabel: 'Farmácia',
    address: 'R. Comendador Souza, 88',
    neighborhood: 'Braz Cubas',
    distance: '1,5 km',
    score: 63,
    totalRatings: 134,
    isVerified: false,
    features: {
      ramp: true, elevator: false, accessibleBathroom: false, accessibleParking: false,
      tactileFloor: false, wideEntrance: true, braille: false, libras: false,
      audioDescription: false, inductionLoop: false, visualAlert: false, noStairs: true,
    },
    mapPos: { x: 318, y: 110 },
    photoUrl: 'https://images.unsplash.com/photo-1585435557343-3b092031a831?w=600&h=300&fit=crop&auto=format',
    hours: 'Seg–Dom 7h–23h',
    phone: '(11) 4725-1122',
    description: 'Farmácia com entrada acessível por rampa, mas sem banheiro adaptado.',
  },
];

export interface Review {
  id: string;
  userName: string;
  userInitials: string;
  disability: DisabilityType;
  date: string;
  comment: string;
  score: number;
  establishmentId: string;
}

export const reviews: Review[] = [
  {
    id: 'r1', userName: 'Maria Silva', userInitials: 'MS', disability: 'motor',
    date: '28 mai. 2026', score: 90, establishmentId: '1',
    comment: 'Rampa bem conservada. Elevadores funcionando em todos os andares. Banheiro adaptado no 2º andar.',
  },
  {
    id: 'r2', userName: 'Carlos Mendes', userInitials: 'CM', disability: 'visual',
    date: '15 mai. 2026', score: 75, establishmentId: '1',
    comment: 'Piso tátil bem sinalizado. Falta informação em Braille nos painéis dos elevadores.',
  },
  {
    id: 'r3', userName: 'Ana Lima', userInitials: 'AL', disability: 'auditory',
    date: '10 mai. 2026', score: 80, establishmentId: '2',
    comment: 'Atendimento com intérprete de Libras disponível na recepção. Muito atencioso.',
  },
  {
    id: 'r4', userName: 'Pedro Costa', userInitials: 'PC', disability: 'motor',
    date: '5 mai. 2026', score: 95, establishmentId: '4',
    comment: 'Melhor banco em termos de acessibilidade. Piso tátil perfeito e caixas na altura certa.',
  },
];

export const CHECKLIST_SECTIONS = [
  {
    id: 'access',
    title: 'Acesso e Entrada',
    icon: 'DoorOpen',
    color: '#1A73E8',
    items: [
      { id: 'ramp', label: 'Rampa de acesso', key: 'ramp' as keyof AccessibilityFeatures },
      { id: 'wide-entrance', label: 'Entrada larga (mín. 80cm)', key: 'wideEntrance' as keyof AccessibilityFeatures },
      { id: 'tactile-floor', label: 'Piso tátil de alerta', key: 'tactileFloor' as keyof AccessibilityFeatures },
      { id: 'accessible-parking', label: 'Vaga de estacionamento acessível', key: 'accessibleParking' as keyof AccessibilityFeatures },
      { id: 'no-stairs', label: 'Sem degraus na entrada', key: 'noStairs' as keyof AccessibilityFeatures },
    ],
  },
  {
    id: 'circulation',
    title: 'Circulação Interna',
    icon: 'MoveHorizontal',
    color: '#1565C0',
    items: [
      { id: 'elevator', label: 'Elevador acessível', key: 'elevator' as keyof AccessibilityFeatures },
    ],
  },
  {
    id: 'sanitation',
    title: 'Sanitários',
    icon: 'Bath',
    color: '#0288D1',
    items: [
      { id: 'accessible-bathroom', label: 'Banheiro adaptado (PCD)', key: 'accessibleBathroom' as keyof AccessibilityFeatures },
    ],
  },
  {
    id: 'communication',
    title: 'Comunicação Visual e Auditiva',
    icon: 'MessageSquare',
    color: '#34A853',
    items: [
      { id: 'braille', label: 'Informações em Braille', key: 'braille' as keyof AccessibilityFeatures },
      { id: 'libras', label: 'Atendimento em Libras', key: 'libras' as keyof AccessibilityFeatures },
      { id: 'visual-alert', label: 'Alertas visuais (sirene luminosa)', key: 'visualAlert' as keyof AccessibilityFeatures },
      { id: 'audio-description', label: 'Descrição de áudio', key: 'audioDescription' as keyof AccessibilityFeatures },
    ],
  },
  {
    id: 'tech',
    title: 'Tecnologia Assistiva',
    icon: 'Headphones',
    color: '#7B1FA2',
    items: [
      { id: 'induction-loop', label: 'Loop de indução magnética', key: 'inductionLoop' as keyof AccessibilityFeatures },
    ],
  },
];

export interface Contribution {
  id: string;
  type: 'checklist' | 'photo' | 'review';
  establishmentName: string;
  category: string;
  date: string;
  score?: number;
  photosCount?: number;
  comment?: string;
  points: number;
  verified: boolean;
}

export const MY_CONTRIBUTIONS: Contribution[] = [
  {
    id: 'c1', type: 'checklist', establishmentName: 'Shopping Mogi',
    category: 'Shopping', date: '1 jun. 2026', score: 88, points: 50, verified: true,
  },
  {
    id: 'c2', type: 'photo', establishmentName: 'Shopping Mogi',
    category: 'Shopping', date: '1 jun. 2026', photosCount: 3, points: 30, verified: true,
  },
  {
    id: 'c3', type: 'checklist', establishmentName: 'Banco do Brasil',
    category: 'Banco', date: '25 mai. 2026', score: 91, points: 50, verified: true,
  },
  {
    id: 'c4', type: 'review', establishmentName: 'Hospital das Clínicas',
    category: 'Saúde', date: '18 mai. 2026', score: 74,
    comment: 'Intérprete de Libras na recepção.', points: 20, verified: false,
  },
  {
    id: 'c5', type: 'checklist', establishmentName: 'Farmácia São João',
    category: 'Farmácia', date: '10 mai. 2026', score: 63, points: 50, verified: true,
  },
  {
    id: 'c6', type: 'photo', establishmentName: 'Banco do Brasil',
    category: 'Banco', date: '25 mai. 2026', photosCount: 2, points: 20, verified: true,
  },
];

export const MY_PROFILE = {
  name: 'João Oliveira',
  initials: 'JO',
  username: '@joao.mogi',
  disabilities: ['motor', 'visual'] as DisabilityType[],
  totalContributions: 23,
  totalPhotos: 18,
  totalPoints: 740,
  memberSince: 'jan. 2025',
  verifiedRatings: 19,
  badges: [
    { id: 'b1', label: 'Avaliador Bronze', icon: '🥉', color: '#CD7F32' },
    { id: 'b2', label: 'Top Contribuidor', icon: '⭐', color: '#F9AB00' },
    { id: 'b3', label: 'Verificado', icon: '✅', color: '#34A853' },
  ],
};

export function getScoreLabel(score: number): { label: string; color: string; bg: string } {
  if (score >= 80) return { label: 'Alta acessibilidade', color: '#1E8735', bg: '#E6F4EA' };
  if (score >= 60) return { label: 'Média acessibilidade', color: '#E37400', bg: '#FEF7E0' };
  if (score >= 40) return { label: 'Baixa acessibilidade', color: '#C5221F', bg: '#FCE8E6' };
  return { label: 'Sem acessibilidade', color: '#B31412', bg: '#FCE8E6' };
}

export function getScoreColor(score: number): string {
  if (score >= 80) return '#34A853';
  if (score >= 60) return '#F9AB00';
  if (score >= 40) return '#FF6D00';
  return '#EA4335';
}
