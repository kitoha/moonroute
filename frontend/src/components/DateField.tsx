import { useId, useState } from 'react'
import { addDays, addOneYear, formatShortDate } from '../lib/koreanTime'
import { FieldError, fieldLabel, textInput } from './FormField'

type DateChoice = 'today' | 'tomorrow' | 'other'

type DateFieldProps = {
  today: string
  value: string
  onChange: (date: string) => void
  error: string | null
  disabled?: boolean
}

export function DateField({ today, value, onChange, error, disabled }: DateFieldProps) {
  const id = useId()
  const errorId = `${id}-error`
  const tomorrow = addDays(today, 1)
  const [choice, setChoice] = useState<DateChoice>(() => {
    if (value === today) {
      return 'today'
    }
    return value === tomorrow ? 'tomorrow' : 'other'
  })

  const options: { choice: DateChoice; label: string; date: string }[] = [
    { choice: 'today', label: `오늘 ${formatShortDate(today)}`, date: today },
    { choice: 'tomorrow', label: '내일', date: tomorrow },
    { choice: 'other', label: '다른 날', date: '' },
  ]

  return (
    <fieldset disabled={disabled} className="flex flex-col">
      <legend className={`${fieldLabel} mb-2`}>날짜</legend>
      <div className="flex flex-wrap gap-2">
        {options.map((option) => (
          <label
            key={option.choice}
            className="flex min-h-11 cursor-pointer items-center rounded-full border border-line px-4.5 text-[15px] outline-accent outline-offset-2 has-checked:border-accent has-checked:bg-accent-deep has-checked:font-semibold has-focus-visible:outline-2"
          >
            <input
              type="radio"
              name={`${id}-choice`}
              checked={choice === option.choice}
              onChange={() => {
                setChoice(option.choice)
                onChange(option.date)
              }}
              className="sr-only"
            />
            {option.label}
          </label>
        ))}
      </div>
      {choice === 'other' && (
        <input
          type="date"
          aria-label="모임 날짜"
          required
          min={addDays(today, -1)}
          max={addOneYear(today)}
          value={value}
          onChange={(event) => onChange(event.target.value)}
          aria-invalid={error !== null}
          aria-describedby={error ? errorId : undefined}
          className={`${textInput} mt-3 rounded-field px-4`}
        />
      )}
      <div className="mt-2 empty:hidden">
        <FieldError id={errorId} message={error} />
      </div>
    </fieldset>
  )
}
