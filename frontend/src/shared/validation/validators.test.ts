import { describe, expect, it } from 'vitest'
import {
  normalizePhone,
  validateEmail,
  validatePassword,
  validatePhone,
  validateRepeatPassword,
  validateText,
} from './validators'

describe('validateEmail', () => {
  it.each(['a@b.co', 'Hello_1-x@sub.example-site.com', `${'a'.repeat(248)}@b.com`])(
    'accepts %s',
    (email) => expect(validateEmail(email)).toBeUndefined(),
  )

  it.each([
    '',
    'hello@coral',
    'a.b@c.com',
    'a+b@c.com',
    'a@@c.com',
    'a@b@c.com',
    'a@c..com',
    'a@.com',
    'a b@c.com',
    `${'a'.repeat(249)}@b.com`,
  ])('rejects %j', (email) => expect(validateEmail(email)).toBeDefined())

  it('explains that dots before the @ are not allowed', () => {
    expect(validateEmail('first.last@example.com')).toMatch(/no dots/)
    expect(validateEmail('hello@coral')).toBe('Enter a valid email address')
  })
})

describe('validatePhone', () => {
  it.each(['+84912345678', '+1 (212) 555-0100', '+61 412 345 678', '+8491234567890'.slice(0, 14)])(
    'accepts %s',
    (phone) => expect(validatePhone(phone)).toBeUndefined(),
  )

  it.each(['', '0912345678', '+84', '+84 12ab', '+999123456', '+841234567890123', '+01234'])(
    'rejects %j',
    (phone) => expect(validatePhone(phone)).toBeDefined(),
  )

  it('allows 12 digits after the calling code but not 13', () => {
    expect(validatePhone(`+84${'1'.repeat(12)}`)).toBeUndefined()
    expect(validatePhone(`+84${'1'.repeat(13)}`)).toBeDefined()
  })

  it('normalizes to + and digits', () => {
    expect(normalizePhone(' +84 (91) 234-5678 ')).toBe('+84912345678')
  })
})

describe('validatePassword', () => {
  it('accepts a password with 8 characters, a number, a capital and a special character', () => {
    expect(validatePassword('Abcdef1!')).toBeUndefined()
  })

  it.each(['', 'Abcde1!', 'abcdef1!', 'Abcdefg!', 'Abcdefg1', `A1!${'a'.repeat(254)}`])(
    'rejects %j',
    (password) => expect(validatePassword(password)).toBeDefined(),
  )

  it('compares the repeated password exactly', () => {
    expect(validateRepeatPassword('Abcdef1!', 'Abcdef1!')).toBeUndefined()
    expect(validateRepeatPassword('Abcdef1! ', 'Abcdef1!')).toBe('Passwords do not match')
  })
})

describe('validateText', () => {
  it('requires a value within the limit', () => {
    expect(validateText('   ', 'Address', 5)).toBe('Address is required')
    expect(validateText('123456', 'Address', 5)).toBe('Address must be at most 5 characters')
    expect(validateText(' 12345 ', 'Address', 5)).toBeUndefined()
  })
})
