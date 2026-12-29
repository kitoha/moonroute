import { useQuery } from '@tanstack/react-query'
import { type KeyboardEvent, type Ref, useEffect, useId, useRef, useState } from 'react'
import { isTooManyRequests } from '../api/client'
import { type Place, searchPlaces } from '../api/places'
import { tooManyRequestsMessage } from '../lib/failureMessages'
import { useDebouncedValue } from '../lib/useDebouncedValue'
import { FieldError, fieldLabel, textInput } from './FormField'
import { CheckIcon, SearchIcon } from './icons'

const searchDelayMilliseconds = 300
const maximumKeywordLength = 50

type PlaceComboboxProps = {
  label: string
  placeholder: string
  selectedPlace: Place | null
  onSelect: (place: Place | null) => void
  error: string | null
  disabled?: boolean
  inputRef?: Ref<HTMLInputElement>
}

export function PlaceCombobox({
  label,
  placeholder,
  selectedPlace,
  onSelect,
  error,
  disabled,
  inputRef,
}: PlaceComboboxProps) {
  const id = useId()
  const inputId = `${id}-input`
  const listId = `${id}-list`
  const errorId = `${id}-error`
  const descriptionId = `${id}-description`
  const optionId = (index: number) => `${id}-option-${index}`

  const field = useRef<HTMLDivElement>(null)
  const [inputText, setInputText] = useState(selectedPlace?.name ?? '')
  const [isOpen, setIsOpen] = useState(false)
  const [activeIndex, setActiveIndex] = useState(-1)

  const keyword = inputText.trim()
  const debouncedKeyword = useDebouncedValue(keyword, searchDelayMilliseconds)
  const isKeywordSettled = keyword === debouncedKeyword
  const search = useQuery({
    queryKey: ['places', debouncedKeyword],
    queryFn: ({ signal }) => searchPlaces(debouncedKeyword, signal),
    enabled: isOpen && isKeywordSettled && keyword !== '',
    staleTime: 60_000,
  })

  const isPanelOpen = isOpen && keyword !== ''
  const places = isPanelOpen && isKeywordSettled ? (search.data?.places ?? []) : []
  const unsupportedStations =
    isPanelOpen && isKeywordSettled ? (search.data?.unsupportedStations ?? []) : []
  const isListVisible = places.length > 0
  const activePlace = places[activeIndex]
  const searchFailed = isPanelOpen && isKeywordSettled && search.isError && !search.isFetching

  useEffect(() => {
    if (isListVisible) {
      field.current?.scrollIntoView({ block: 'start' })
    }
  }, [isListVisible])

  function reopenSearch() {
    if (!selectedPlace) {
      setIsOpen(true)
    }
  }

  function changeText(text: string) {
    setInputText(text)
    setIsOpen(true)
    setActiveIndex(-1)
    if (selectedPlace) {
      onSelect(null)
    }
  }

  function select(place: Place) {
    setInputText(place.name)
    setIsOpen(false)
    setActiveIndex(-1)
    onSelect(place)
  }

  function moveActiveOption(step: 1 | -1) {
    if (!isOpen) {
      setIsOpen(true)
      return
    }
    if (places.length === 0) {
      return
    }
    const startIndex = activeIndex === -1 && step === -1 ? 0 : activeIndex
    setActiveIndex((startIndex + step + places.length) % places.length)
  }

  function handleKeyDown(event: KeyboardEvent<HTMLInputElement>) {
    if (event.nativeEvent.isComposing || event.keyCode === 229) {
      return
    }
    if (event.key === 'ArrowDown' || event.key === 'ArrowUp') {
      event.preventDefault()
      moveActiveOption(event.key === 'ArrowDown' ? 1 : -1)
    } else if (event.key === 'Enter' && activePlace) {
      event.preventDefault()
      select(activePlace)
    } else if (event.key === 'Enter' && !selectedPlace) {
      event.preventDefault()
      setIsOpen(true)
    } else if (event.key === 'Escape' && isPanelOpen) {
      event.preventDefault()
      setIsOpen(false)
      setActiveIndex(-1)
    }
  }

  function describeSearch() {
    if (!isPanelOpen) {
      return null
    }
    if (!isKeywordSettled || search.isFetching) {
      return '역과 정류장을 찾는 중이에요'
    }
    if (search.isError) {
      return isTooManyRequests(search.error)
        ? tooManyRequestsMessage
        : '역과 정류장을 검색하지 못했어요'
    }
    if (places.length === 0) {
      return '찾는 곳이 없어요. 주소 대신 잠실역처럼 역이나 버스 정류장 이름으로 검색해 주세요'
    }
    return `${places.length}곳을 찾았어요. 목록에서 골라 주세요`
  }

  const searchStatus = describeSearch()
  const describedBy = [error ? errorId : null, selectedPlace ? descriptionId : null]
    .filter(Boolean)
    .join(' ')

  return (
    <div ref={field} className="flex scroll-mt-16 flex-col gap-2">
      <label htmlFor={inputId} className={fieldLabel}>
        {label}
      </label>
      <div className="relative">
        <SearchIcon className="pointer-events-none absolute top-1/2 left-4 size-4.5 -translate-y-1/2 text-ink-faint" />
        <input
          id={inputId}
          ref={inputRef}
          type="text"
          role="combobox"
          autoComplete="off"
          autoCorrect="off"
          spellCheck={false}
          enterKeyHint="search"
          placeholder={placeholder}
          maxLength={maximumKeywordLength}
          value={inputText}
          disabled={disabled}
          aria-autocomplete="list"
          aria-expanded={isListVisible}
          aria-controls={isListVisible ? listId : undefined}
          aria-activedescendant={activePlace ? optionId(activeIndex) : undefined}
          aria-invalid={error !== null}
          aria-describedby={describedBy || undefined}
          onChange={(event) => changeText(event.target.value)}
          onKeyDown={handleKeyDown}
          onFocus={reopenSearch}
          onClick={reopenSearch}
          onBlur={() => setIsOpen(false)}
          className={`${textInput} rounded-full pr-12 pl-11`}
        />
        {selectedPlace && (
          <CheckIcon className="pointer-events-none absolute top-1/2 right-4 size-5 -translate-y-1/2 text-accent" />
        )}
      </div>
      {selectedPlace?.description && (
        <p id={descriptionId} className="text-[13px] text-ink-muted">
          {selectedPlace.description}
        </p>
      )}
      <FieldError id={errorId} message={error} />
      {selectedPlace?.supported === false && (
        <p className="text-[13px] text-warning">
          이 역의 노선은 아직 계산하지 못해요. 가까운 다른 역이 있으면 그 역을 골라 주세요.
        </p>
      )}
      {unsupportedStations.length > 0 && (
        <p role="note" className="text-[13px] text-warning">
          {unsupportedStations.join(', ')}(GTX-A)은 아직 지원하지 않아요. 가까운 다른 역을 골라
          주세요.
        </p>
      )}
      {isListVisible && (
        <div
          id={listId}
          role="listbox"
          aria-label={`${label} 검색 결과`}
          onPointerDown={(event) => event.preventDefault()}
          onMouseDown={(event) => event.preventDefault()}
          className="divide-y divide-line overflow-hidden rounded-field bg-surface"
        >
          {places.map((place, index) => (
            <button
              type="button"
              key={`${place.name}-${place.lat}-${place.lng}`}
              id={optionId(index)}
              role="option"
              tabIndex={-1}
              aria-selected={index === activeIndex}
              onClick={() => select(place)}
              onPointerMove={() => setActiveIndex(index)}
              className={`flex min-h-15 w-full flex-col justify-center gap-0.5 px-4 py-2.5 text-left ${
                index === activeIndex ? 'bg-surface-strong' : ''
              }`}
            >
              <span className="text-base">{place.name}</span>
              <span className="text-[13px] text-ink-muted">
                {place.description}
                {place.supported === false && (
                  <span className="text-warning"> · 아직 계산 안 됨</span>
                )}
              </span>
            </button>
          ))}
        </div>
      )}
      <p
        role="status"
        className={isListVisible || !searchStatus ? 'sr-only' : 'text-[13px] text-ink-muted'}
      >
        {searchStatus}
      </p>
      {searchFailed && (
        <button
          type="button"
          onMouseDown={(event) => event.preventDefault()}
          onClick={() => search.refetch()}
          className="min-h-11 self-start text-[15px] text-accent"
        >
          다시 검색
        </button>
      )}
    </div>
  )
}
