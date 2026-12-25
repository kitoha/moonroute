type AvatarProps = { nickname: string; className: string }

export function Avatar({ nickname, className }: AvatarProps) {
  return (
    <span
      aria-hidden="true"
      className={`flex flex-none items-center justify-center rounded-full font-semibold ${className}`}
    >
      {Array.from(nickname)[0]}
    </span>
  )
}
