import SwiftUI

/// Hoe de getekende hond zich gedraagt.
enum DogMood: Equatable {
    /// Rustig zitten, af en toe kwispelen en knipperen.
    case idle
    /// Heel blij: snel kwispelen, tong uit, hartjes.
    case happy
    /// Wacht op eten: scheve kop, treurige ogen, lege bak.
    case hungry
    /// Slaapt met "Zzz".
    case sleeping
}

/// Een getekende, geanimeerde hond (puur SwiftUI-vormen, geen afbeeldingen). Tik erop voor een "Woef!".
struct AnimatedDog: View {
    var mood: DogMood

    @State private var barkStart: Date?

    private static let fur = Color(red: 0.91, green: 0.66, blue: 0.34)
    private static let furDark = Color(red: 0.69, green: 0.45, blue: 0.20)
    private static let cream = Color(red: 0.99, green: 0.93, blue: 0.82)
    private static let ink = Color(red: 0.16, green: 0.12, blue: 0.10)
    private static let tongue = Color(red: 0.95, green: 0.45, blue: 0.50)

    var body: some View {
        TimelineView(.animation(minimumInterval: 1 / 30)) { context in
            let t = context.date.timeIntervalSinceReferenceDate
            let bark = barkProgress(at: context.date)
            canvas(t: t, bark: bark)
        }
        .frame(width: 200, height: 180)
        .contentShape(Rectangle())
        .onTapGesture {
            barkStart = Date()
        }
        .sensoryFeedback(.impact(weight: .light), trigger: barkStart)
        .accessibilityElement()
        .accessibilityLabel(accessibilityText)
        .accessibilityHint("Tik voor een woef")
    }

    private var accessibilityText: String {
        switch mood {
        case .idle: "Je hond zit rustig."
        case .happy: "Je hond is blij en kwispelt."
        case .hungry: "Je hond wacht op eten."
        case .sleeping: "Je hond slaapt."
        }
    }

    /// 0...1 tijdens een blaf, anders nil.
    private func barkProgress(at date: Date) -> Double? {
        guard let barkStart else { return nil }
        let value = date.timeIntervalSince(barkStart) / 1.1
        return value < 1 ? value : nil
    }

    // MARK: Tekening

    private func canvas(t: TimeInterval, bark: Double?) -> some View {
        let sleeping = mood == .sleeping
        let barking = bark != nil
        let effectiveMood: DogMood = barking ? .happy : mood

        // Kwispelen: snelheid en uitslag hangen af van de stemming.
        let wagSpeed: Double
        let wagAmount: Double
        switch effectiveMood {
        case .happy: (wagSpeed, wagAmount) = (13, 32)
        case .idle: (wagSpeed, wagAmount) = (3.2, 8 + 12 * max(0, sin(t * 0.7)))
        case .hungry: (wagSpeed, wagAmount) = (2.2, 7)
        case .sleeping: (wagSpeed, wagAmount) = (0, 0)
        }
        let tailAngle = sin(t * wagSpeed) * wagAmount

        // Ademhaling en huppeltje.
        let breathe = sin(t * (sleeping ? 1.6 : 2.4)) * (sleeping ? 0.022 : 0.012)
        let hop = effectiveMood == .happy ? -abs(sin(t * 6.5)) * 5 : 0
        let barkHop = bark.map { -sin($0 * .pi * 3) * 8 } ?? 0

        // Hoofd: scheef bij honger, naar beneden bij slapen.
        let headTilt: Double =
            switch mood {
            case .hungry: sin(t * 0.9) * 5 + 7
            case .sleeping: -9
            default: sin(t * 0.6) * 2
            }
        let headDrop: CGFloat = sleeping ? 20 : (mood == .hungry ? 4 : 0)

        // Knipperen: elke ~4 seconden even dicht.
        let blink = (t.truncatingRemainder(dividingBy: 4.2) < 0.14) && !sleeping
        let eyesClosed = sleeping || blink
        let happyEyes = effectiveMood == .happy && !blink

        let earSway = effectiveMood == .happy ? sin(t * wagSpeed + 1) * 6 : sin(t * 1.1) * 1.5
        let earDroop: Double = mood == .hungry ? 10 : (sleeping ? 14 : 0)

        return ZStack {
            // Schaduw op de grond
            Ellipse()
                .fill(.black.opacity(0.10))
                .frame(width: 112, height: 14)
                .position(x: 100, y: 168)

            if mood == .hungry && !barking { bowl }

            // Staart (achter het lijf, kwispelt vanaf de basis)
            Capsule()
                .fill(Self.furDark)
                .frame(width: 15, height: 58)
                .rotationEffect(.degrees(40 + tailAngle), anchor: .bottom)
                .position(x: 142, y: 112)
                .offset(y: hop + barkHop)

            Group {
                // Lijf
                Ellipse()
                    .fill(Self.fur)
                    .frame(width: 90, height: 84)
                    .scaleEffect(x: 1 + breathe * 0.4, y: 1 + breathe, anchor: .bottom)
                    .position(x: 100, y: 128)
                Ellipse()
                    .fill(Self.cream)
                    .frame(width: 46, height: 54)
                    .position(x: 100, y: 136)

                // Voorpoten
                paw.position(x: 80, y: 156)
                paw.position(x: 120, y: 156)

                head(
                    eyesClosed: eyesClosed, happyEyes: happyEyes, earSway: earSway, earDroop: earDroop,
                    mood: effectiveMood, t: t, bark: bark
                )
                .rotationEffect(.degrees(headTilt), anchor: .init(x: 0.5, y: 0.66))
                .offset(y: headDrop)
            }
            .offset(y: hop + barkHop)

            if sleeping { sleepingZs(t: t) }
            if effectiveMood == .happy { hearts(t: t) }
            if let bark { bubble(progress: bark) }
        }
        .frame(width: 200, height: 180)
    }

    private var paw: some View {
        ZStack {
            RoundedRectangle(cornerRadius: 10, style: .continuous)
                .fill(Self.fur)
                .frame(width: 22, height: 40)
            Ellipse()
                .fill(Self.cream)
                .frame(width: 26, height: 13)
                .offset(y: 15)
        }
    }

    private func head(
        eyesClosed: Bool, happyEyes: Bool, earSway: Double, earDroop: Double, mood: DogMood, t: TimeInterval,
        bark: Double?
    ) -> some View {
        ZStack {
            // Oren, zwaaien licht mee
            ear.rotationEffect(.degrees(18 + earSway + earDroop), anchor: .top).position(x: 55, y: 62)
            ear.rotationEffect(.degrees(-18 - earSway - earDroop), anchor: .top).position(x: 145, y: 62)

            Ellipse().fill(Self.fur).frame(width: 96, height: 84).position(x: 100, y: 78)

            // Bles en snuit
            Capsule().fill(Self.cream).frame(width: 18, height: 40).position(x: 100, y: 54)
            Ellipse().fill(Self.cream).frame(width: 52, height: 38).position(x: 100, y: 98)

            // Ogen
            eye(at: CGPoint(x: 78, y: 76), closed: eyesClosed, happy: happyEyes, sad: mood == .hungry)
            eye(at: CGPoint(x: 122, y: 76), closed: eyesClosed, happy: happyEyes, sad: mood == .hungry)

            // Wenkbrauwen bij honger (schuin omhoog: smekend)
            if mood == .hungry {
                Capsule().fill(Self.furDark).frame(width: 14, height: 4).rotationEffect(.degrees(-18))
                    .position(x: 77, y: 63)
                Capsule().fill(Self.furDark).frame(width: 14, height: 4).rotationEffect(.degrees(18))
                    .position(x: 123, y: 63)
            }

            // Neus
            RoundedRectangle(cornerRadius: 6, style: .continuous)
                .fill(Self.ink)
                .frame(width: 17, height: 12)
                .position(x: 100, y: 89)

            mouth(mood: mood, t: t, bark: bark)
        }
        .frame(width: 200, height: 180)
    }

    private var ear: some View {
        Ellipse().fill(Self.furDark).frame(width: 30, height: 56)
    }

    private func eye(at point: CGPoint, closed: Bool, happy: Bool, sad: Bool) -> some View {
        ZStack {
            if closed {
                Capsule().fill(Self.ink).frame(width: 13, height: 3).position(point)
            } else if happy {
                // "^"-ogen
                Circle().trim(from: 0.5, to: 1).stroke(Self.ink, style: StrokeStyle(lineWidth: 3.2, lineCap: .round))
                    .frame(width: 13, height: 13).position(x: point.x, y: point.y + 3)
            } else {
                Ellipse().fill(Self.ink).frame(width: 12, height: sad ? 15 : 13).position(point)
                Circle().fill(.white).frame(width: 4.5, height: 4.5).position(x: point.x + 2, y: point.y - 3)
            }
        }
    }

    private func mouth(mood: DogMood, t: TimeInterval, bark: Double?) -> some View {
        let open: CGFloat = bark != nil ? 14 : (mood == .happy ? 7 + 3 * CGFloat(sin(t * 9)) : 0)
        return ZStack {
            // Streepje onder de neus en lachje
            Path { path in
                path.move(to: CGPoint(x: 100, y: 95))
                path.addLine(to: CGPoint(x: 100, y: 102))
            }
            .stroke(Self.ink, style: StrokeStyle(lineWidth: 2.2, lineCap: .round))

            if mood == .sleeping {
                Path { path in
                    path.move(to: CGPoint(x: 90, y: 104))
                    path.addQuadCurve(to: CGPoint(x: 110, y: 104), control: CGPoint(x: 100, y: 108))
                }
                .stroke(Self.ink, style: StrokeStyle(lineWidth: 2.2, lineCap: .round))
            } else if mood == .hungry {
                Path { path in
                    path.move(to: CGPoint(x: 91, y: 108))
                    path.addQuadCurve(to: CGPoint(x: 109, y: 108), control: CGPoint(x: 100, y: 102))
                }
                .stroke(Self.ink, style: StrokeStyle(lineWidth: 2.2, lineCap: .round))
            } else {
                Path { path in
                    path.move(to: CGPoint(x: 89, y: 102))
                    path.addQuadCurve(to: CGPoint(x: 100, y: 102), control: CGPoint(x: 94, y: 110))
                    path.addQuadCurve(to: CGPoint(x: 111, y: 102), control: CGPoint(x: 106, y: 110))
                }
                .stroke(Self.ink, style: StrokeStyle(lineWidth: 2.2, lineCap: .round, lineJoin: .round))
                if open > 0 {
                    Capsule().fill(Self.tongue).frame(width: 15, height: open)
                        .position(x: 100, y: 106 + open / 2)
                }
            }
        }
    }

    private var bowl: some View {
        ZStack {
            Ellipse().fill(Self.ink.opacity(0.16)).frame(width: 66, height: 12).offset(y: 12)
            UnevenRoundedRectangle(bottomLeadingRadius: 22, bottomTrailingRadius: 22)
                .fill(Theme.forest)
                .frame(width: 62, height: 24)
            Capsule().fill(Theme.forest.opacity(0.7)).frame(width: 66, height: 7).offset(y: -12)
        }
        .position(x: 100, y: 158)
        .offset(x: 0, y: 4)
        .scaleEffect(0.82)
        .offset(x: -66, y: 4)
    }

    private func sleepingZs(t: TimeInterval) -> some View {
        ZStack {
            ForEach(0..<3, id: \.self) { index in
                let phase = (t * 0.45 + Double(index) / 3).truncatingRemainder(dividingBy: 1)
                Text("z")
                    .font(.system(size: 16 + CGFloat(index) * 5, weight: .bold, design: .rounded))
                    .foregroundStyle(Theme.muted.opacity(1 - phase))
                    .position(x: 150 + CGFloat(phase * 20) + CGFloat(sin(phase * 6)) * 3, y: 52 - CGFloat(phase * 44))
            }
        }
    }

    private func hearts(t: TimeInterval) -> some View {
        ZStack {
            ForEach(0..<3, id: \.self) { index in
                let phase = (t * 0.7 + Double(index) / 3).truncatingRemainder(dividingBy: 1)
                Image(systemName: "heart.fill")
                    .font(.system(size: 12 + CGFloat(index % 2) * 4))
                    .foregroundStyle(Theme.bad.opacity(1 - phase))
                    .position(x: 18 + CGFloat(index) * 11 + CGFloat(sin(phase * 7 + Double(index))) * 5, y: 56 - CGFloat(phase * 46))
            }
        }
    }

    private func bubble(progress: Double) -> some View {
        Text("Woef!")
            .font(.system(size: 15, weight: .heavy, design: .rounded))
            .foregroundStyle(Self.ink)
            .padding(.horizontal, 10)
            .padding(.vertical, 5)
            .background(.white, in: Capsule())
            .shadow(color: .black.opacity(0.12), radius: 3, y: 1)
            .scaleEffect(0.6 + min(progress * 6, 1) * 0.4)
            .opacity(progress > 0.8 ? (1 - progress) * 5 : 1)
            .position(x: 158, y: 36)
    }
}

/// De hond op een zachte achtergrond, voor bovenaan het Vandaag-scherm.
struct DogScene: View {
    var mood: DogMood

    var body: some View {
        ZStack {
            LinearGradient(
                colors: [Theme.forestLight, Theme.forestLight.opacity(0.55)], startPoint: .top, endPoint: .bottom)
            if mood == .sleeping {
                Image(systemName: "moon.stars.fill")
                    .font(.title)
                    .foregroundStyle(Theme.apricot)
                    .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
                    .padding(18)
            } else {
                Image(systemName: "sun.max.fill")
                    .font(.title)
                    .foregroundStyle(Theme.apricot)
                    .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
                    .padding(18)
            }
            AnimatedDog(mood: mood)
                .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .bottom)
        }
        .frame(height: 190)
        .clipShape(RoundedRectangle(cornerRadius: Theme.bigRadius, style: .continuous))
        .animation(.easeInOut(duration: 0.4), value: mood)
    }
}
