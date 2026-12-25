import type { ComponentProps } from 'react'

export const fieldLabel = 'font-semibold text-ink-muted text-sm'

export const textInput =
  'h-13 w-full border border-surface-strong bg-surface text-[17px] placeholder:text-ink-faint focus:border-accent focus:outline-1 focus:outline-accent focus:outline-offset-0 aria-invalid:border-warning'

type FieldErrorProps = { id: string; message: string | null }

export function FieldError({ id, message }: FieldErrorProps) {
  return message ? (
    <p id={id} className="text-[13px] text-warning">
      {message}
    </p>
  ) : null
}

type TextFieldProps = ComponentProps<'input'> & { id: string; label: string; error: string | null }

export function TextField({ id, label, error, ...inputProps }: TextFieldProps) {
  const errorId = `${id}-error`
  return (
    <div className="flex flex-col gap-2">
      <label htmlFor={id} className={fieldLabel}>
        {label}
      </label>
      <input
        id={id}
        autoComplete="off"
        aria-invalid={error !== null}
        aria-describedby={error ? errorId : undefined}
        className={`${textInput} rounded-field px-4`}
        {...inputProps}
      />
      <FieldError id={errorId} message={error} />
    </div>
  )
}
