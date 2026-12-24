/**
 * Field rules shared by registration, login and profile (PP-REG-M01-M03). They mirror what
 * account-service accepts; the backend stays the authority.
 */

/** ITU calling codes (the set libphonenumber supports). They are prefix-free. */
const CALLING_CODES = new Set(
  (
    '1 7 20 27 30 31 32 33 34 36 39 40 41 43 44 45 46 47 48 49 51 52 53 54 55 56 57 58 60 61 62 ' +
    '63 64 65 66 81 82 84 86 90 91 92 93 94 95 98 211 212 213 216 218 220 221 222 223 224 225 ' +
    '226 227 228 229 230 231 232 233 234 235 236 237 238 239 240 241 242 243 244 245 246 247 ' +
    '248 249 250 251 252 253 254 255 256 257 258 260 261 262 263 264 265 266 267 268 269 290 ' +
    '291 297 298 299 350 351 352 353 354 355 356 357 358 359 370 371 372 373 374 375 376 377 ' +
    '378 380 381 382 383 385 386 387 389 420 421 423 500 501 502 503 504 505 506 507 508 509 ' +
    '590 591 592 593 594 595 596 597 598 599 670 672 673 674 675 676 677 678 679 680 681 682 ' +
    '683 685 686 687 688 689 690 691 692 800 808 850 852 853 855 856 870 878 880 881 882 883 ' +
    '886 888 960 961 962 963 964 965 966 967 968 970 971 972 973 974 975 976 977 979 992 993 ' +
    '994 995 996 998'
  ).split(' '),
)

const EMAIL = /^[A-Za-z0-9_-]+@[A-Za-z0-9_-]+(\.[A-Za-z0-9_-]+)+$/
const MAX_EMAIL = 254
const MAX_PASSWORD = 256
export const MAX_COMPANY_NAME = 150
export const MAX_ADDRESS = 255

export const normalizeEmail = (value: string) => value.trim().toLowerCase()

/** The one phone representation sent to the backend (registration and login): +<code><number>. */
export const normalizePhone = (value: string) => value.replace(/[\s().-]/g, '')

export function validateEmail(value: string): string | undefined {
  const email = value.trim()
  if (!email) return 'Email is required'
  // PP-REG-M02 is stricter than real email rules, so say what a normal address gets wrong.
  if (/^[^@\s]*[^@\sA-Za-z0-9_-][^@\s]*@[^@\s]+$/.test(email)) {
    return 'Before the @, use only letters, numbers, hyphens and underscores (no dots)'
  }
  if (email.length > MAX_EMAIL || !EMAIL.test(email)) return 'Enter a valid email address'
}

export function validatePhone(value: string): string | undefined {
  const phone = normalizePhone(value)
  if (!phone) return 'Phone number is required'
  const digits = /^\+([1-9]\d{1,14})$/.exec(phone)?.[1]
  const code = digits && [1, 2, 3].map((n) => digits.slice(0, n)).find((c) => CALLING_CODES.has(c))
  const subscriber = code ? digits.length - code.length : 0
  if (subscriber < 1 || subscriber > 12) {
    return 'Enter a valid phone number, starting with + and the country code'
  }
}

export function validatePassword(value: string): string | undefined {
  if (!value) return 'Password is required'
  if (value.length > MAX_PASSWORD) return `Password must be at most ${MAX_PASSWORD} characters`
  if (
    [...value].length < 8 ||
    !/\p{Nd}/u.test(value) ||
    !/\p{Lu}/u.test(value) ||
    !/[\p{P}\p{S}]/u.test(value)
  ) {
    return 'At least 8 characters, with 1 uppercase letter, 1 number and 1 special character'
  }
}

export function validateRepeatPassword(value: string, password: string): string | undefined {
  if (!value) return 'Repeat your password'
  if (value !== password) return 'Passwords do not match'
}

export function validateText(value: string, label: string, max: number): string | undefined {
  const text = value.trim()
  if (!text) return `${label} is required`
  if ([...text].length > max) return `${label} must be at most ${max} characters`
}

export function validateCountry(value: string): string | undefined {
  if (!value) return 'Country of residence is required'
}
