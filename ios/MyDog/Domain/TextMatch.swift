import Foundation

/// Tekstvergelijking die tegen typfouten kan ("banaat" ≈ "banaan").
enum TextMatch {
    /// Aantal wijzigingen (invoegen, verwijderen, vervangen, twee letters omwisselen) tussen twee woorden.
    static func distance(_ a: String, _ b: String) -> Int {
        let x = Array(a)
        let y = Array(b)
        if x.isEmpty { return y.count }
        if y.isEmpty { return x.count }
        var rows = [[Int]](repeating: [Int](repeating: 0, count: y.count + 1), count: x.count + 1)
        for i in 0...x.count { rows[i][0] = i }
        for j in 0...y.count { rows[0][j] = j }
        for i in 1...x.count {
            for j in 1...y.count {
                let cost = x[i - 1] == y[j - 1] ? 0 : 1
                rows[i][j] = min(rows[i - 1][j] + 1, rows[i][j - 1] + 1, rows[i - 1][j - 1] + cost)
                if i > 1, j > 1, x[i - 1] == y[j - 2], x[i - 2] == y[j - 1] {
                    rows[i][j] = min(rows[i][j], rows[i - 2][j - 2] + 1)
                }
            }
        }
        return rows[x.count][y.count]
    }

    /// Hoeveel fouten we toestaan voor een woord van deze lengte.
    static func allowedErrors(for length: Int) -> Int {
        switch length {
        case ..<4: 0
        case 4...5: 1
        case 6...9: 2 - (length <= 6 ? 1 : 0)
        default: 3 - (length <= 12 ? 1 : 0)
        }
    }
}
