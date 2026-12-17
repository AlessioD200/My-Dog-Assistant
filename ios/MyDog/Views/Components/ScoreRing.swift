import SwiftUI

/// Ronde score-indicator (0-100) met een zachte animatie.
struct ScoreRing: View {
    var score: Int
    var color: Color
    var size: CGFloat = 96
    var lineWidth: CGFloat = 10
    var caption: String?
    var trackColor: Color?
    var textColor: Color = Theme.ink

    @State private var progress: Double = 0

    var body: some View {
        ZStack {
            Circle().stroke(trackColor ?? color.opacity(0.18), lineWidth: lineWidth)
            Circle()
                .trim(from: 0, to: progress)
                .stroke(color, style: StrokeStyle(lineWidth: lineWidth, lineCap: .round))
                .rotationEffect(.degrees(-90))
            VStack(spacing: 0) {
                Text("\(score)")
                    .font(.system(size: size / 3.4, weight: .bold, design: .rounded))
                    .foregroundStyle(textColor)
                if let caption {
                    Text(caption).font(.caption2.weight(.medium)).foregroundStyle(textColor.opacity(0.7))
                }
            }
        }
        .frame(width: size, height: size)
        .onAppear { withAnimation(.easeOut(duration: 0.9)) { progress = Double(score) / 100 } }
        .onChange(of: score) { _, new in withAnimation(.easeOut(duration: 0.6)) { progress = Double(new) / 100 } }
    }
}
