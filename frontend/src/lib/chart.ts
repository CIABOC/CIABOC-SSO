/** Whole, round numbers for the axis: 0 up to at least the largest value, in at most four steps. */
export function ticksFor(max: number): number[] {
  const growth = [2, 2.5, 2]   // 1, 2, 5, 10, 20, 50, 100, ...
  let step = 1
  for (let i = 0; step * 4 < max; i++) step *= growth[i % 3]
  const steps = Math.max(1, Math.ceil(max / step))
  return Array.from({ length: steps + 1 }, (_, i) => i * step)
}
