import { useEffect, useRef } from 'react'
import { Button } from '@/headless/button'
import { ImageUploader } from '@/headless/image-uploader'
import '@/modules/auth/auth.css'
import { COUNTRIES } from '@/shared/form/countries'
import { SelectField, TextField } from '@/shared/form/FormField'
import { initials } from '@/shared/format/initials'
import { logoSrc } from './accountProfileService'
import './profile.css'
import { useAccountProfile, type ProfileField } from './useAccountProfile'

const LABELS: Record<ProfileField, string> = {
  email: 'Email',
  companyName: 'Company name',
  phone: 'Phone',
  countryOfResidence: 'Country of residence',
  address: 'Address',
}

const INPUTS: Partial<Record<ProfileField, { type?: string; autoComplete: string }>> = {
  email: { type: 'email', autoComplete: 'email' },
  companyName: { autoComplete: 'organization' },
  phone: { type: 'tel', autoComplete: 'tel' },
  address: { autoComplete: 'street-address' },
}

const display = (field: ProfileField, value: string) =>
  (field === 'countryOfResidence' && COUNTRIES.find((c) => c.code === value)?.name) || value

export function ProfileView() {
  const account = useAccountProfile()
  const { profile, draft, errors, rejections, saveError } = account
  const form = useRef<HTMLFormElement>(null)

  useEffect(() => {
    if (rejections > 0) {
      form.current?.querySelector<HTMLElement>('[aria-invalid="true"]')?.focus()
    }
  }, [rejections])

  if (account.loading) return <p role="status">Loading your profile…</p>
  if (!profile) return null

  return (
    <div className="profile">
      {account.loadError && (
        <div className="auth-alert auth-alert--error profile__load-error" role="alert">
          <span>Couldn't refresh your profile. {account.loadError}</span>
          <Button variant="secondary" onPress={account.reload}>
            Reload
          </Button>
        </div>
      )}

      <section className="auth-card" aria-labelledby="profile-title">
        <h1 id="profile-title">{draft ? 'Edit profile' : 'Profile'}</h1>
        {account.saved && (
          <p className="auth-alert auth-alert--success" role="status">
            Profile saved
          </p>
        )}

        {draft ? (
          <form ref={form} noValidate onSubmit={(event) => event.preventDefault()}>
            {saveError ? (
              <p className="auth-alert auth-alert--error" role="alert">
                {saveError}
              </p>
            ) : (
              account.hasChanges && (
                <p className="auth-alert profile__unsaved" role="status">
                  You have unsaved changes
                </p>
              )
            )}
            {account.fields.map((field) => (
              <div key={field}>
                {field === 'countryOfResidence' ? (
                  <SelectField
                    label={LABELS[field]}
                    autoComplete="country"
                    value={draft[field]}
                    error={errors[field]}
                    onChange={(event) => account.setValue(field, event.target.value)}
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
                    label={LABELS[field]}
                    {...INPUTS[field]}
                    value={draft[field]}
                    error={errors[field]}
                    onChange={(event) => account.setValue(field, event.target.value)}
                  />
                )}
                {account.isChanged(field) && (
                  <p className="profile__saved-value">
                    Saved value: {display(field, account.savedValue(field)) || 'none'}
                  </p>
                )}
              </div>
            ))}
            <Button type="submit" onPress={account.save} loadingText="Saving…">
              {saveError ? 'Try again' : 'Save changes'}
            </Button>
            <Button variant="secondary" onPress={account.discard}>
              Discard
            </Button>
          </form>
        ) : (
          <>
            <dl className="profile__rows">
              {(['email', 'companyName', 'phone', 'countryOfResidence', 'address'] as const).map(
                (field) => (
                  <div key={field}>
                    <dt>{LABELS[field]}</dt>
                    <dd>{display(field, account.savedValue(field)) || 'Not set'}</dd>
                  </div>
                ),
              )}
            </dl>
            {profile.authProvider === 'GOOGLE' && (
              <p className="auth-alert">You sign in with Google, so your email is managed there.</p>
            )}
            <Button variant="secondary" onPress={account.edit}>
              Edit profile
            </Button>
          </>
        )}
      </section>

      <section className="auth-card" aria-labelledby="logo-title">
        <h2 id="logo-title">Company logo</h2>
        <ImageUploader
          label="Company logo"
          currentImageUrl={logoSrc(profile.logoUrl)}
          uploadLabel="Save logo"
          successMessage="Logo saved."
          placeholder={initials(profile.companyName || profile.displayName) || 'No image'}
          onUpload={account.uploadLogo}
          getErrorMessage={() => "Couldn't upload the logo. Your current logo is unchanged."}
        />
      </section>
    </div>
  )
}
