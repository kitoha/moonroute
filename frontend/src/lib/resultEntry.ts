export const viewsWithoutHomeState = { viewsWithoutHome: true }

export function choseToViewWithoutHome(locationState: unknown) {
  return (
    typeof locationState === 'object' &&
    locationState !== null &&
    'viewsWithoutHome' in locationState &&
    locationState.viewsWithoutHome === true
  )
}
