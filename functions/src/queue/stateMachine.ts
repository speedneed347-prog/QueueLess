export type TokenStatus =
  | "WAITING"
  | "CALLED"
  | "CHECKED_IN"
  | "SERVING"
  | "SERVED"
  | "SKIPPED"
  | "CANCELLED"
  | "NO_SHOW"
  | "TRANSFERRED";

const LEGAL_TRANSITIONS: Record<TokenStatus, ReadonlySet<TokenStatus>> = {
  WAITING: new Set(["CALLED", "CANCELLED", "TRANSFERRED"]),
  CALLED: new Set(["CHECKED_IN", "SERVING", "SKIPPED", "NO_SHOW", "CANCELLED", "TRANSFERRED"]),
  CHECKED_IN: new Set(["SERVING", "CANCELLED", "TRANSFERRED"]),
  SERVING: new Set(["SERVED", "TRANSFERRED"]),
  SKIPPED: new Set(["CALLED", "NO_SHOW", "CANCELLED"]),
  TRANSFERRED: new Set(["WAITING", "CALLED", "CANCELLED"]),
  SERVED: new Set(),
  CANCELLED: new Set(),
  NO_SHOW: new Set(),
};

export function canTransitionTokenStatus(from: TokenStatus, to: TokenStatus): boolean {
  return LEGAL_TRANSITIONS[from]?.has(to) ?? false;
}

export function assertValidTokenTransition(from: TokenStatus, to: TokenStatus): void {
  if (!canTransitionTokenStatus(from, to)) {
    throw new Error(`Illegal token state transition: ${from} -> ${to}`);
  }
}
