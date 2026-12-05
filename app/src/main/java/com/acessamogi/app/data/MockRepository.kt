package com.acessamogi.app.data

import com.acessamogi.app.model.*

// Exact fixtures from referencias/figma/src/app/data/mockData.ts.
// Intentionally independent totals, dates and achievement progress from the prototype.
object MockRepository {
    val categories = listOf(
        PlaceCategory("all", "Todos", "#5F6368", "#F1F3F4", "LayoutGrid"),
        PlaceCategory("food", "Alimentação", "#EA4335", "#FCE8E6", "Utensils"),
        PlaceCategory("health", "Saúde", "#1A73E8", "#E8F0FE", "HeartPulse"),
        PlaceCategory("shopping", "Compras", "#9334E6", "#F3E8FD", "ShoppingBag"),
        PlaceCategory("bank", "Banco", "#1967D2", "#D2E3FC", "Landmark"),
        PlaceCategory("pharmacy", "Farmácia", "#34A853", "#E6F4EA", "Pill"),
        PlaceCategory("education", "Educação", "#F9AB00", "#FEF7E0", "GraduationCap"),
        PlaceCategory("government", "Serviços", "#00897B", "#E0F2F1", "Building2"),
    )
    val establishments = listOf(
        Establishment(
            id = "1", name = "Shopping Mogi", category = "shopping", categoryLabel = "Shopping",
            address = "Av. V. N. Y. Guimarães, 1001", neighborhood = "Centro", distance = "1,2 km",
            score = 88, totalRatings = 312, isVerified = true,
            features = mapOf("ramp" to true, "elevator" to true, "accessibleBathroom" to true, "accessibleParking" to true, "tactileFloor" to true, "wideEntrance" to true, "braille" to false, "libras" to false, "audioDescription" to false, "inductionLoop" to false, "visualAlert" to true, "noStairs" to false),
            mapPosition = MapPosition(248, 98),
            photoUrl = "https://images.unsplash.com/photo-1555396273-367ea4eb4db5?w=600&h=300&fit=crop&auto=format", hours = "Seg–Dom 10h–22h", phone = "(11) 4728-1234",
            description = "Shopping center com ampla infraestrutura de acessibilidade, incluindo rampas, elevadores e vagas exclusivas.",
        ),
        Establishment(
            id = "2", name = "Hospital das Clínicas", category = "health", categoryLabel = "Saúde",
            address = "R. Voluntários da Pátria, 330", neighborhood = "Vila Moraes", distance = "2,1 km",
            score = 74, totalRatings = 189, isVerified = true,
            features = mapOf("ramp" to true, "elevator" to true, "accessibleBathroom" to true, "accessibleParking" to true, "tactileFloor" to false, "wideEntrance" to true, "braille" to false, "libras" to true, "audioDescription" to false, "inductionLoop" to false, "visualAlert" to false, "noStairs" to false),
            mapPosition = MapPosition(88, 182),
            photoUrl = "https://images.unsplash.com/photo-1519494026892-80bbd2d6fd0d?w=600&h=300&fit=crop&auto=format", hours = "24 horas", phone = "(11) 4798-5000",
            description = "Hospital público com intérprete de Libras disponível na recepção e vagas de estacionamento acessíveis.",
        ),
        Establishment(
            id = "3", name = "Restaurante Sabor & Arte", category = "food", categoryLabel = "Alimentação",
            address = "Av. Francisco Rodrigues Filho, 500", neighborhood = "Jardim Armênia", distance = "800 m",
            score = 48, totalRatings = 76, isVerified = false,
            features = mapOf("ramp" to false, "elevator" to false, "accessibleBathroom" to false, "accessibleParking" to false, "tactileFloor" to false, "wideEntrance" to true, "braille" to false, "libras" to false, "audioDescription" to false, "inductionLoop" to false, "visualAlert" to false, "noStairs" to false),
            mapPosition = MapPosition(162, 148),
            photoUrl = "https://images.unsplash.com/photo-1517248135467-4c7edcad34c4?w=600&h=300&fit=crop&auto=format", hours = "Ter–Dom 11h–15h e 18h–22h", phone = "(11) 4726-3456",
            description = "Restaurante com culinária regional. Entrada sem rampa e banheiro não adaptado.",
        ),
        Establishment(
            id = "4", name = "Banco do Brasil", category = "bank", categoryLabel = "Banco",
            address = "Av. Cândido Xavier, 1200", neighborhood = "Centro", distance = "650 m",
            score = 91, totalRatings = 445, isVerified = true,
            features = mapOf("ramp" to true, "elevator" to true, "accessibleBathroom" to true, "accessibleParking" to true, "tactileFloor" to true, "wideEntrance" to true, "braille" to true, "libras" to false, "audioDescription" to true, "inductionLoop" to false, "visualAlert" to false, "noStairs" to true),
            mapPosition = MapPosition(288, 172),
            photoUrl = "https://images.unsplash.com/photo-1486325212027-8081e485255e?w=600&h=300&fit=crop&auto=format", hours = "Seg–Sex 9h–15h", phone = "(11) 4728-7890",
            description = "Agência com caixas eletrônicos acessíveis, piso tátil completo e cardápios em Braille.",
        ),
        Establishment(
            id = "5", name = "Farmácia São João", category = "pharmacy", categoryLabel = "Farmácia",
            address = "R. Comendador Souza, 88", neighborhood = "Braz Cubas", distance = "1,5 km",
            score = 63, totalRatings = 134, isVerified = false,
            features = mapOf("ramp" to true, "elevator" to false, "accessibleBathroom" to false, "accessibleParking" to false, "tactileFloor" to false, "wideEntrance" to true, "braille" to false, "libras" to false, "audioDescription" to false, "inductionLoop" to false, "visualAlert" to false, "noStairs" to true),
            mapPosition = MapPosition(318, 110),
            photoUrl = "https://images.unsplash.com/photo-1585435557343-3b092031a831?w=600&h=300&fit=crop&auto=format", hours = "Seg–Dom 7h–23h", phone = "(11) 4725-1122",
            description = "Farmácia com entrada acessível por rampa, mas sem banheiro adaptado.",
        ),
    )
    val contributions = listOf(
        Contribution(id = "c1", type = ContributionType.CHECKLIST, establishmentName = "Shopping Mogi",
            category = "Shopping", date = "1 jun. 2026", points = 50, verified = true, score = 88),
        Contribution(id = "c2", type = ContributionType.PHOTO, establishmentName = "Shopping Mogi",
            category = "Shopping", date = "1 jun. 2026", points = 30, verified = true, photosCount = 3),
        Contribution(id = "c3", type = ContributionType.CHECKLIST, establishmentName = "Banco do Brasil",
            category = "Banco", date = "25 mai. 2026", points = 50, verified = true, score = 91),
        Contribution(id = "c4", type = ContributionType.REVIEW, establishmentName = "Hospital das Clínicas",
            category = "Saúde", date = "18 mai. 2026", points = 20, verified = false, score = 74, comment = "Intérprete de Libras na recepção."),
        Contribution(id = "c5", type = ContributionType.CHECKLIST, establishmentName = "Farmácia São João",
            category = "Farmácia", date = "10 mai. 2026", points = 50, verified = true, score = 63),
        Contribution(id = "c6", type = ContributionType.PHOTO, establishmentName = "Banco do Brasil",
            category = "Banco", date = "25 mai. 2026", points = 20, verified = true, photosCount = 2),
    )
    val profile = MockProfile(
        name = "João Oliveira", initials = "JO", username = "@joao.mogi",
        needs = listOf(AccessibilityNeed.MOTOR, AccessibilityNeed.VISUAL),
        totalContributions = 23, totalPhotos = 18, totalPoints = 740,
        memberSince = "jan. 2025", verifiedRatings = 19,
        achievements = listOf(
            Achievement("b1", "Avaliador Bronze", "🥉", "#CD7F32"),
            Achievement("b2", "Top Contribuidor", "⭐", "#F9AB00"),
            Achievement("b3", "Verificado", "✅", "#34A853"),
        ),
    )
    val reviews = listOf(
        CommunityReview("r1", "Maria Silva", "MS", AccessibilityNeed.MOTOR, "28 mai. 2026", 90, "1",
            "Rampa bem conservada. Elevadores funcionando em todos os andares. Banheiro adaptado no 2º andar."),
        CommunityReview("r2", "Carlos Mendes", "CM", AccessibilityNeed.VISUAL, "15 mai. 2026", 75, "1",
            "Piso tátil bem sinalizado. Falta informação em Braille nos painéis dos elevadores."),
        CommunityReview("r3", "Ana Lima", "AL", AccessibilityNeed.AUDITORY, "10 mai. 2026", 80, "2",
            "Atendimento com intérprete de Libras disponível na recepção. Muito atencioso."),
        CommunityReview("r4", "Pedro Costa", "PC", AccessibilityNeed.MOTOR, "5 mai. 2026", 95, "4",
            "Melhor banco em termos de acessibilidade. Piso tátil perfeito e caixas na altura certa."),
    )
    val recentSearches = listOf("Banco acessível", "Restaurante com rampa", "Farmácia Braz Cubas")
    val accessibilityFilters = listOf(
        "ramp" to "Rampa de acesso", "elevator" to "Elevador",
        "parking" to "Estacionamento PCD", "libras" to "Atendimento em Libras",
        "braille" to "Informações em Braille", "bathroom" to "Banheiro adaptado",
    )
}
