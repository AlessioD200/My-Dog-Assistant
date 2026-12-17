import Foundation

/// Praktisch wandeladvies voor de hond bij dit weer.
enum WeatherAdvice {
    private static let flatFaced = ["mops", "franse bulldog", "bulldog", "boxer", "pekingees", "shih tzu", "boston"]

    static func lines(for weather: CurrentWeather, dog: Dog?, breed: BreedInfo?) -> [String] {
        var lines: [String] = []
        let feels = max(weather.tempC, weather.apparentC)
        let code = weather.code

        if (95...99).contains(code) {
            lines.append("Onweer: blijf binnen, veel honden zijn bang voor onweer.")
        }
        if feels >= 27 {
            lines.append(
                "Het is warm. Wandel in de ochtend of avond, neem water mee en voel of het asfalt niet te heet is (hou 7 seconden je hand erop)."
            )
        } else if feels >= 22 {
            lines.append("Warm weer: houd de wandeling kort, zoek schaduw en laat je hond nooit in de auto.")
        }
        if feels >= 22 {
            let name = breed?.name.lowercased() ?? ""
            let sensitive =
                (breed?.healthNotes.contains { $0.lowercased().contains("brachycefaal") } ?? false)
                || flatFaced.contains { name.contains($0) }
            if sensitive {
                lines.append("Platneuzige rassen oververhitten sneller. Wees extra voorzichtig en beperk de inspanning.")
            }
            if dog?.ageGroup == .puppy || dog?.ageGroup == .senior {
                lines.append("Pups en oudere honden hebben meer last van warmte. Laat ze vaak rusten.")
            }
        }
        if weather.tempC <= 0 {
            lines.append("Vorst: strooizout kan de pootjes irriteren, spoel ze na de wandeling af.")
        }
        if (51...67).contains(code) || (80...82).contains(code) {
            lines.append("Regen: droog je hond na de wandeling goed af.")
        }
        if (71...77).contains(code) || (85...86).contains(code) {
            lines.append("Sneeuw: check de pootjes op ijsklompjes tussen de tenen.")
        }
        if lines.isEmpty { lines.append("Fijn weer voor een wandeling.") }
        return lines
    }
}
