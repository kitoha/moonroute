import { requestJson } from './client'

export type Place = {
  name: string
  description: string
  label: string
  lat: number
  lng: number
}

export async function searchPlaces(keyword: string, signal?: AbortSignal): Promise<Place[]> {
  const parameters = new URLSearchParams({ q: keyword })
  const { places } = await requestJson<{ places: Place[] }>(`/api/places/search?${parameters}`, {
    signal,
  })
  return places
}
