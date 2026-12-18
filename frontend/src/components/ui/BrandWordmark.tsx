export function BrandWordmark({
  className = 'h-7 w-auto',
  onDark = false,
}: {
  className?: string
  onDark?: boolean
}) {
  return (
    <svg
      xmlns="http://www.w3.org/2000/svg"
      viewBox="0 0 92 36"
      fill="none"
      role="img"
      aria-label="AlumX"
      className={className}
    >
      <text
        x="2"
        y="27"
        fontFamily="Poppins, -apple-system, BlinkMacSystemFont, sans-serif"
        fontSize="23"
        fontWeight="700"
        letterSpacing="-0.5"
        className={onDark ? 'fill-white' : 'fill-zinc-950 dark:fill-[#FAFAFA]'}
      >
        Alum
      </text>
      <text
        x="58"
        y="29"
        fontFamily="Poppins, -apple-system, BlinkMacSystemFont, sans-serif"
        fontSize="30"
        fontWeight="800"
        fontStyle="italic"
        className={onDark ? 'fill-[#BEF264]' : 'fill-lime-600 dark:fill-[#BEF264]'}
      >
        X
      </text>
    </svg>
  )
}
