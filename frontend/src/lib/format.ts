/** All times are shown in the institution's time zone, whatever the computer is set to. */
export const TIME_ZONE = 'Asia/Colombo'

const dateTimeFormat = new Intl.DateTimeFormat('en-GB', {
  timeZone: TIME_ZONE, day: '2-digit', month: 'short', year: 'numeric', hour: '2-digit', minute: '2-digit', hour12: true,
})
const dayFormat = new Intl.DateTimeFormat('en-GB', { timeZone: 'UTC', weekday: 'long', day: 'numeric', month: 'short' })
const shortDayFormat = new Intl.DateTimeFormat('en-GB', { timeZone: 'UTC', day: 'numeric', month: 'short' })

export function formatDateTime(iso: string | null | undefined): string {
  return iso ? dateTimeFormat.format(new Date(iso)) : 'Never'
}

/** A calendar date (yyyy-mm-dd) in words, without any time-zone shift: "Monday 28 Dec", or "28 Dec" when short. */
export function formatDay(isoDate: string, short = false): string {
  return (short ? shortDayFormat : dayFormat).format(new Date(`${isoDate}T00:00:00Z`))
}

export function plural(count: number, one: string, many = `${one}s`): string {
  return `${count.toLocaleString('en')} ${count === 1 ? one : many}`
}
