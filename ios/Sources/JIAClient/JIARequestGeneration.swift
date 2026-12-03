import Foundation

/// A small value type for rejecting stale async responses after a refresh or retry starts.
public struct JIARequestGeneration: Sendable, Equatable {
    private var generation: UInt64 = 0

    public init() {}

    /// Starts a new request and invalidates every token returned by earlier calls.
    @discardableResult
    public mutating func begin() -> UInt64 {
        generation &+= 1
        return generation
    }

    /// Returns true only for the most recently started request.
    public func isCurrent(_ token: UInt64) -> Bool {
        token == generation
    }

    /// Invalidates outstanding requests, for example when a view disappears.
    public mutating func invalidate() {
        generation &+= 1
    }
}
