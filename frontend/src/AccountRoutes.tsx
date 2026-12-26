import { lazy, Suspense, startTransition, useEffect, useState } from 'react'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { Avatar } from './reports/Photo'
const Workspace = lazy(() => import('./reports/Workspace'))
import { Link, Navigate, useLocation, useNavigate } from 'react-router-dom'
import { useForm } from 'react-hook-form'
import { z } from 'zod'
import { zodResolver } from '@hookform/resolvers/zod'
import { ArrowLeft, ArrowRight, Eye, EyeOff, ShieldCheck } from 'lucide-react'
import App from './App'
import mark from './mark.svg'
import map from './map.svg'
import { changePassword, edit, Failure, logout, openSession, submit, type Profile } from './session'
import './account.css'

const pages = {
  login: ['Welcome back', 'Sign in to manage your LostLink account.', 'Sign in'],
  register: ['Create your account', 'We’ll send a verification link to your email.', 'Create account'],
  resend: ['Verify your email', 'Request a fresh link for your unverified account.', 'Send verification link'],
  verify: ['Confirm your email', 'Continue to activate your LostLink account.', 'Verify email'],
  forgot: ['Forgot your password?', 'Enter your email to request a password reset link.', 'Send reset link'],
  reset: ['Reset your password', 'Choose a new password to sign out all devices.', 'Reset password'],
  change: ['Change password', 'Updating your password signs you out on all devices.', 'Change password'],
  profile: ['My profile', 'Manage your name and email preferences.', 'Save changes']
}
type Page = keyof typeof pages
const actions = { forgot: 'password/forgot', reset: 'password/reset', verify: 'verify', register: 'register', resend: 'resend' }
const newPassword = z.string().min(12, 'Use at least 12 characters.').refine(
  p => !!p.trim() && new TextEncoder().encode(p).length <= 72, 'Use a nonblank password of at most 72 bytes.')
const displayName = z.string().trim().min(2, 'Use at least two characters.').max(60)
const email = z.email('Enter a valid email address.').max(254)
const required = z.string().min(1, 'Enter your password.')
const schemas = {
  login: z.object({ email, password: required }),
  register: z.object({ displayName, email, password: newPassword }),
  resend: z.object({ email }),
  verify: z.object({}),
  forgot: z.object({ email }),
  reset: z.object({ password: newPassword }),
  change: z.object({ currentPassword: required, password: newPassword }),
  profile: z.object({ displayName, emailAlerts: z.boolean() })
}
type Fields = { displayName?: string; email?: string; currentPassword?: string; password?: string; emailAlerts?: boolean }
type Props = { page: Page; profile: Profile | null; update: (profile: Profile | null) => void }

function AccountForm({ page, profile, update }: Props) {
  const navigate = useNavigate()
  const location = useLocation()
  const [token] = useState(() => location.hash.slice(1))
  const [notice, setNotice] = useState<string>(location.state?.notice || '')
  const [problem, setProblem] = useState('')
  const [show, setShow] = useState(false)
  const [leaving, setLeaving] = useState(false)
  const [title, intro, action] = pages[page]
  const { register, handleSubmit, formState: { errors, isSubmitting } } = useForm<Fields>({
    resolver: zodResolver(schemas[page] as z.ZodType<Fields, Fields>),
    defaultValues: page === 'profile' ? { displayName: profile?.displayName, emailAlerts: profile?.emailAlerts } : {}
  })
  useEffect(() => {
    if (location.hash) navigate(location.pathname, { replace: true })
  }, [location.hash, location.pathname, navigate])

  function signIn(message: string) {
    startTransition(() => {
      update(null)
      navigate('/login', { replace: true, state: { notice: message } })
    })
  }

  async function save(fields: Fields) {
    setProblem('')
    setNotice('')
    try {
      if (page === 'login') {
        update(await openSession(fields))
        navigate(location.state?.returnTo || '/profile', { replace: true })
      } else if (page === 'profile') {
        update(await edit(fields))
        setNotice('Your profile has been saved.')
      } else if (page === 'change') {
        await changePassword(fields)
        signIn('Password changed. Sign in again.')
      } else {
        const redeem = page === 'verify' || page === 'reset'
        await submit(actions[page], redeem ? { ...fields, token } : fields)
        if (page === 'verify') signIn('Email verified. You can sign in now.')
        else if (page === 'reset') {
          signIn('Password reset. Sign in with your new password.')
        } else setNotice('Check your inbox. If your address is eligible, a link will arrive shortly.')
      }
    } catch (error) {
      const code = error instanceof Failure ? error.status : 0
      if (code === 401 && page !== 'login') {
        return signIn('Your session expired. Sign in again.')
      }
      if (code === 429) setProblem('Too many attempts. Please wait a minute.')
      else if (code === 401) setProblem('Check your email and password, and make sure your email is verified.')
      else if (code === 403 && page === 'change') setProblem('Check your current password and try again.')
      else if (code === 400 && (page === 'verify' || page === 'reset')) setProblem('This link is invalid or expired. Request a new link.')
      else setProblem('Unable to complete this request. Please try again.')
    }
  }

  async function leave() {
    setLeaving(true)
    try {
      await logout()
      startTransition(() => {
        update(null)
        navigate('/', { replace: true })
      })
    } catch {
      setProblem('Sign out failed. Please retry when connected.')
      setLeaving(false)
    }
  }

  const field = (key: Exclude<keyof Fields, 'emailAlerts'>, label: string, type: string, autoComplete: string) =>
    <div className="field">
      <label htmlFor={key}>{label}</label>
      <div className="relative">
        <input id={key} type={type === 'password' && show ? 'text' : type} autoComplete={autoComplete}
          aria-invalid={!!errors[key]} aria-describedby={errors[key] ? key + '-error' : undefined} {...register(key)} />
        {key === 'password' && <button type="button" className="reveal" aria-label={show ? 'Hide passwords' : 'Show passwords'}
          onClick={() => setShow(!show)}>{show ? <EyeOff size={18}/> : <Eye size={18}/>}</button>}
      </div>
      {errors[key] && <small role="alert" id={key + '-error'}>{errors[key]?.message}</small>}
    </div>

  return <div className="account-panel">
    <div className="eyebrow">LostLink account</div>
    <h1>{title}</h1><p>{intro}</p>
    {notice && <p role="status">{notice}</p>}
    {problem && <p role="alert">{problem}</p>}
    {page === 'profile' && <>
      <p className="verified"><ShieldCheck size={18}/>{profile?.email}</p>
      <Avatar/>
      <Link className="flex mt-4" to="/dashboard">Open my dashboard <ArrowRight size={16}/></Link>
    </>}
    <form noValidate onSubmit={handleSubmit(save)}>
      {'displayName' in schemas[page].shape && field('displayName', 'Display name', 'text', 'name')}
      {'email' in schemas[page].shape && field('email', 'Email address', 'email', 'email')}
      {page === 'change' && field('currentPassword', 'Current password', 'password', 'current-password')}
      {'password' in schemas[page].shape && field('password', ['change','reset'].includes(page) ? 'New password' : 'Password',
        'password', page === 'login' ? 'current-password' : 'new-password')}
      {['register','change','reset'].includes(page) && <small>Use at least 12 characters, up to 72 bytes.</small>}
      {page === 'login' && <Link className="forgot" to="/forgot">Forgot password?</Link>}
      {page === 'profile' && <label className="flex gap-2"><input type="checkbox" {...register('emailAlerts')}/>Email me about potential matches</label>}
      <button className="primary" disabled={isSubmitting || leaving}>{isSubmitting ? 'Working…' : action}<ArrowRight size={18}/></button>
    </form>
    <div className="choices">
      {page === 'profile' ? <><Link to="/change">Change password</Link><button disabled={leaving || isSubmitting} onClick={leave}>Sign out</button></>
        : page === 'change' ? <Link to="/profile">Back to profile</Link>
        : <>
          {page === 'login' ? <Link to="/register">Create account</Link> : <Link to="/login">Back to sign in</Link>}
          {['login','verify','register'].includes(page) && <Link to="/resend">Resend verification</Link>}
          {page === 'reset' && <Link to="/forgot">Request new link</Link>}
        </>}
    </div>
  </div>
}

function MemberSession({ children }: { children: React.ReactNode }) {
  const [client] = useState(() => new QueryClient({ defaultOptions: {
    queries: { retry: false, staleTime: 0, gcTime: 60000 }
  } }))
  return <QueryClientProvider client={client}>{children}</QueryClientProvider>
}

export default function AccountRoutes() {
  const [profile, setProfile] = useState<Profile | null>()
  const [offline, setOffline] = useState(false)
  const { pathname, search } = useLocation()
  const workspace = /^\/(dashboard|organizations|admin|explore|reports|claims|messages|notifications)(\/|$)/.test(pathname)
  const page = pathname.slice(1) as Page
  useEffect(() => {
    openSession().then(setProfile).catch(error => {
      if (!(error instanceof Failure && error.status === 401)) setOffline(true)
      setProfile(null)
    })
  }, [])
  if (!workspace && !Object.hasOwn(pages, page)) return <App signedIn={!!profile}/>
  if (profile === undefined) return <main className="py-20" role="status">Checking your session…</main>
  if (!profile && (workspace || page === 'profile' || page === 'change')) {
    if (offline) return <main className="py-20">Unable to check your session. <a href="/profile">Try again</a></main>
    return <Navigate to="/login" state={{returnTo: pathname + search}} replace/>
  }
  if (profile && ['register','login','forgot','resend','verify','reset'].includes(page)) return <Navigate to="/profile" replace/>
  if (workspace && profile) return <MemberSession key={profile.id}>
    <Suspense fallback={<main role="status">Opening reports…</main>}><Workspace profile={profile}/></Suspense>
  </MemberSession>
  return <MemberSession key={profile?.id}>
    <header><nav><Link className="logo" to="/"><img src={mark} width="40" alt=""/>LostLink</Link>
      {profile && <Link to="/explore">Explore</Link>}
      <Link className="flex" to="/"><ArrowLeft size={16}/>Home</Link></nav></header>
    <main className="account">
      <div className="intro"><h2>Lost something?<br/><em>Find it together.</em></h2><img src={map} alt=""/></div>
      <AccountForm key={page} page={page} profile={profile} update={setProfile}/>
    </main>
  </MemberSession>
}
