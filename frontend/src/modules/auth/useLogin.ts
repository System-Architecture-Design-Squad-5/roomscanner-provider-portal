import { useState } from 'react'
import { tokenStore } from '@/shared/http/tokenStore'
import {
  normalizeEmail,
  normalizePhone,
  validateEmail,
  validatePhone,
} from '@/shared/validation/validators'
import { useAppDispatch } from '@/state/hooks'
import { profileLoaded } from '@/state/profileSlice'
import { toLoginError, type LoginError } from './authErrors'
import { authService } from './authService'

interface LoginFields {
  identifier?: string
  password?: string
}

function validateIdentifier(value: string) {
  if (!value.trim()) return 'Email or phone is required'
  return value.includes('@') ? validateEmail(value) : validatePhone(value)
}

export function useLogin() {
  const dispatch = useAppDispatch()
  const [values, setValues] = useState({ identifier: '', password: '' })
  const [errors, setErrors] = useState<LoginFields>({})
  const [failure, setFailure] = useState<LoginError>()
  const [rejections, setRejections] = useState(0)

  const setValue = (field: keyof LoginFields, value: string) => {
    setValues((current) => ({ ...current, [field]: value }))
    setErrors((current) => ({ ...current, [field]: undefined }))
    // A lock belongs to one account, so another identifier can be tried.
    if (field === 'identifier') setFailure(undefined)
  }

  const submit = async () => {
    const invalid: LoginFields = {
      identifier: validateIdentifier(values.identifier),
      password: values.password ? undefined : 'Password is required',
    }
    setErrors(invalid)
    if (invalid.identifier || invalid.password) return setRejections((count) => count + 1)

    setFailure(undefined)
    const { identifier, password } = values
    try {
      await authService.login({
        identifier: identifier.includes('@')
          ? normalizeEmail(identifier)
          : normalizePhone(identifier),
        password,
      })
      dispatch(profileLoaded(await authService.currentProfile()))
    } catch (error) {
      tokenStore.clear()
      setFailure(toLoginError(error))
    }
  }

  return { values, errors, failure, rejections, setValue, submit }
}
