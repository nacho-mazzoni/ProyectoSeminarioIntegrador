import { getSaborColor } from "@/lib/sabor-color";

const CHIPS = [
  [72, 62, 20], [96, 40, -30], [122, 54, 40], [88, 84, -15], [116, 88, 25], [140, 78, -40], [62, 90, 50], [104, 66, 10],
] as const;

/** Illustrated scoop in the flavor's color, in a cup with the brand's awning stripes. Decorative. */
export function Bocha({ nombre, className }: { nombre: string; className?: string }) {
  const { fondo } = getSaborColor(nombre);
  const conChips = /granizad|chip/i.test(nombre);

  return (
    <svg viewBox="0 0 200 190" aria-hidden="true" className={className} strokeLinejoin="round" strokeLinecap="round">
      <path d="M50 112h100l-13 66H63z" fill="var(--crema-claro)" />
      <path d="M66 112h17l3 66H77zM100 112h17l-3 66h-14zM134 112h16l-13 66h-9z" fill="var(--caramelo)" />
      <path d="M50 112h100l-13 66H63z" fill="none" stroke="var(--chocolate)" strokeWidth="3" />
      <path
        d="M42 100C40 52 66 20 100 20s60 32 58 80c6 5 4 17-7 17-4 7-15 8-20 1-5 8-17 8-22 0-5 8-17 8-22 0-5 7-17 7-21 0-6 5-16 4-19-2-11 0-14-11-7-16z"
        fill={fondo}
        stroke="var(--chocolate)"
        strokeWidth="3"
      />
      {conChips && CHIPS.map(([x, y, giro]) => (
        <rect key={`${x}-${y}`} x={x - 5} y={y - 2} width="10" height="4.5" rx="1" fill="var(--sabor-chocolate)" transform={`rotate(${giro} ${x} ${y})`} />
      ))}
      <path d="M60 72c3-18 13-30 27-36" fill="none" stroke="var(--crema-claro)" strokeOpacity="0.7" strokeWidth="6" />
    </svg>
  );
}
