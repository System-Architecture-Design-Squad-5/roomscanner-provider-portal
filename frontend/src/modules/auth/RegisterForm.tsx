import { useEffect, useRef } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { Button } from '@/headless/button'
import { COUNTRIES } from '@/shared/form/countries'
import { SelectField, TextField } from '@/shared/form/FormField'
import { ActivationPending } from './ActivationPending'
import './auth.css'
import { GoogleButton } from './GoogleButton'
import { useRegistration, type RegistrationField, type SsoSignUp } from './useRegistration'

const TEXT_FIELDS: Record<
  Exclude<RegistrationField, 'countryOfResidence'>,
  { label: string; type?: string; autoComplete: string; placeholder?: string }
> = {
  email: { label: 'Email', type: 'email', autoComplete: 'email' },
  phone: { label: 'Phone', type: 'tel', autoComplete: 'tel', placeholder: '+84912345678' },
  companyName: { label: 'Company name', autoComplete: 'organization' },
  address: { label: 'Address', autoComplete: 'street-address' },
  password: { label: 'Password', type: 'password', autoComplete: 'new-password' },
  repeatPassword: { label: 'Repeat password', type: 'password', autoComplete: 'new-password' },
}

/** Local registration, or with `sso` the missing details of a Google sign-up. */
export function RegisterForm({ sso }: { sso?: SsoSignUp }) {
  const registration = useRegistration(sso)
  const { fields, values, errors, formError, rejections, submitted, setValue } = registration
  const navigate = useNavigate()
  const form = useRef<HTMLFormElement>(null)

  useEffect(() => {
    if (rejections > 0) {
      form.current?.querySelector<HTMLElement>('[aria-invalid="true"]')?.focus()
    }
  }, [rejections])

  if (submitted && !sso) {
    return (
      <ActivationPending
        email={submitted.email}
        notice={registration.resendNotice}
        onResend={registration.resend}
      />
    )
  }

  if (submitted) {
    return (
      <section className="auth-card" aria-labelledby="register-title">
        <h1 id="register-title">Registration complete</h1>
        <p role="status">Your account is ready. Sign in with Google to continue.</p>
        <Button onPress={() => navigate('/login')}>Go to sign in</Button>
      </section>
    )
  }

  return (
    <section className="auth-card" aria-labelledby="register-title">
      <h1 id="register-title">{sso ? 'Complete your profile' : 'Create provider account'}</h1>
      {sso && <p>Google gave us your email and name. We only need the rest.</p>}
      {formError && (
        <p className="auth-alert auth-alert--error" role="alert">
          {formError}
        </p>
      )}
      <form ref={form} noValidate onSubmit={(event) => event.preventDefault()}>
        {fields.map((field) =>
          field === 'countryOfResidence' ? (
            <SelectField
              key={field}
              label="Country of residence"
              autoComplete="country"
              required
              value={values.countryOfResidence}
              error={errors.countryOfResidence}
              onChange={(event) => setValue(field, event.target.value)}
            >
              <option value="">Select a country</option>
              {COUNTRIES.map(({ code, name }) => (
                <option key={code} value={code}>
                  {name}
                </option>
              ))}
            </SelectField>
          ) : (
            <TextField
              key={field}
              {...TEXT_FIELDS[field]}
              required
              value={values[field]}
              error={errors[field]}
              onChange={(event) => setValue(field, event.target.value)}
            />
          ),
        )}
        <Button
          type="submit"
          onPress={registration.submit}
          loadingText={sso ? 'Finishing…' : 'Creating account…'}
        >
          {sso ? 'Finish registration' : 'Create account'}
        </Button>
      </form>
      {!sso && <GoogleButton />}
      <Link className="btn btn--secondary" to="/login">
        Sign in instead
      </Link>
    </section>
  )
}
