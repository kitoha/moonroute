import { requestJson } from './client'

export type Place = {
  name: string
  description: string
  label: string
  lat: number
  lng: number
}

export async function searchPlaces(keyword: string, signal?: AbortSignal): Promise<Place[]> {
  const { places } = await requestJson<{ places: Place[] }>('/api/places/search', {
    method: 'POST',
    body: { query: keyword },
    signal,
  })
  return places
}
