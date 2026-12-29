import { requestJson } from './client'

export type Place = {
  name: string
  description: string
  label: string
  lat: number
  lng: number
  supported?: boolean
}

export type PlaceSearchResult = { places: Place[]; unsupportedStations?: string[] }

export function searchPlaces(keyword: string, signal?: AbortSignal) {
  return requestJson<PlaceSearchResult>('/api/places/search', {
    method: 'POST',
    body: { query: keyword },
    signal,
  })
}
