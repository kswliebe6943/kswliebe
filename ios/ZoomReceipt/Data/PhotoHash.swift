import Foundation
import CryptoKit

/// 사진을 가볍게 알아보는 표식. 사진 원본은 남기지 않고 이 값만 저장한다.
enum PhotoHash {

    private static let hexDigits = Array("0123456789abcdef")
    private static let byteCount = 8

    /// 같은 사진이면 같은 값. 앞 8바이트(64비트)만 쓴다.
    static func of(_ data: Data) -> String {
        if data.isEmpty { return "" }
        let digest = SHA256.hash(data: data)
        var text = ""
        text.reserveCapacity(byteCount * 2)
        for (index, byte) in digest.enumerated() where index < byteCount {
            let value = Int(byte)
            text.append(hexDigits[(value >> 4) & 0x0F])
            text.append(hexDigits[value & 0x0F])
        }
        return text
    }
}
