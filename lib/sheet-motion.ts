/** Shared web sheet anchors; velocity is positive downwards, px/ms. */
export const messageSheetAnchors = [.6, .9, 1] as const;
export function clampSheetFraction(value: number): number {
  return Math.max(.6, Math.min(1, value));
}
export function snapMessageSheet(fraction: number, velocity: number): number {
  const value = clampSheetFraction(fraction);
  if (velocity < -.42) return messageSheetAnchors.find(a => a > value + .005) ?? 1;
  if (velocity > .42) return [...messageSheetAnchors].reverse().find(a => a < value - .005) ?? .6;
  return messageSheetAnchors.reduce<number>((best, a) => Math.abs(a-value) < Math.abs(best-value) ? a : best, .9);
}
