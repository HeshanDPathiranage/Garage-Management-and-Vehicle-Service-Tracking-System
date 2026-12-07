import { lazy, Suspense, useCallback, useEffect, useMemo, useRef, useState } from 'react'
import type { FormEvent } from 'react'
import { motion, useScroll, useTransform } from 'framer-motion'
import {
  Activity,
  ArrowDownRight,
  ArrowRight,
  ArrowUpRight,
  Bell,
  BriefcaseBusiness,
  CalendarDays,
  CarFront,
  Check,
  ChevronDown,
  CircleHelp,
  ClipboardList,
  Clock3,
  ChevronLeft,
  ChevronRight,
  Download,
  FileText,
  Gauge,
  LayoutDashboard,
  LogOut,
  Mail,
  MapPin,
  Menu,
  MoreHorizontal,
  Package,
  Pencil,
  Phone,
  Plus,
  Search,
  ShieldCheck,
  Sparkles,
  UserPlus,
  UsersRound,
  Wrench,
  X,
} from 'lucide-react'
import { api, setAuthTokens, type ApiError } from './api'
import './App.css'
import fleetBayImg from './assets/fleet-bay.jpg'
import fleetEngineImg from './assets/fleet-engine.jpg'
import fleetGtImg from './assets/fleet-gt.jpg'
const StatusChart = lazy(() => import('./components/StatusChart'))
const HeroWheel3D = lazy(() => import('./components/HeroWheel3D'))

type Role = 'ADMIN' | 'MECHANIC' | 'RECEPTIONIST' | 'CUSTOMER'
type User = { id: string; fullName: string; email: string; role: Role }
type JobStatus =
  | 'PENDING_APPOINTMENT'
  | 'CHECKED_IN'
  | 'IN_PROGRESS'
  | 'AWAITING_PARTS'
  | 'QUALITY_CHECK'
  | 'COMPLETED'
  | 'DELIVERED'
type Vehicle = {
  id: string
  ownerId: string
  licensePlate: string
  make: string
  model: string
  year: number
  mileage: number
}
type Job = {
  id: string
  vehicleId: string
  vehicleLabel: string
  customerId: string
  assignedMechanicId: string | null
  assignedMechanicName: string | null
  requestedService: string
  appointmentAt: string
  status: JobStatus
  usedParts: { sku: string; name: string; quantity: number }[]
  statusHistory: { status: JobStatus; changedAt: string }[]
  diagnosticNote: string | null
  diagnosticNoteUpdatedAt: string | null
  diagnosticNoteUpdatedBy: string | null
  damagePhotos: string[]
  createdAt: string
}
type MechanicOption = { id: string; fullName: string }
type StaffAccount = { id: string; fullName: string; email: string; phone: string | null; role: 'MECHANIC' | 'RECEPTIONIST' }
type CustomerAccount = { id: string; fullName: string; email: string; phone: string | null; role: 'CUSTOMER' }
type Part = {
  id: string
  sku: string
  name: string
  category: string
  unitPrice: number
  stockQuantity: number
  reorderLevel: number
  lowStock: boolean
  imageUrl: string | null
}
type Invoice = {
  id: string
  jobId: string
  amount: number
  invoiceDate: string
  status: 'PAID' | 'UNPAID'
}
type InspectionStatus = 'PENDING' | 'APPROVED' | 'DECLINED'
type InspectionItem = {
  id: string
  jobId: string
  partName: string
  description: string
  photoUrl: string | null
  estimatedCost: number
  status: InspectionStatus
  createdAt: string
  updatedAt: string
  createdBy: string
}
type CustomerNotification = {
  id: string
  userId: string
  message: string
  isRead: boolean
  createdAt: string
}
type Summary = {
  activeJobs: number
  completedToday: number
  lowStockItems: number
  lowStock: Part[]
  statusBreakdown: { status: string; count: number }[]
}
type AuditLog = {
  id: string
  actorId: string
  actorRole: string
  action: string
  targetCollection: string
  targetId: string
  beforeSummary: string | null
  afterSummary: string | null
  timestamp: string
}
type AuditPage = { content: AuditLog[]; number: number; totalPages: number; totalElements: number }
type Page = 'Overview' | 'Job cards' | 'Vehicles' | 'Inventory' | 'Customers' | 'Team' | 'Audit Logs'

const statusNames: Record<JobStatus, string> = {
  PENDING_APPOINTMENT: 'Requested',
  CHECKED_IN: 'Checked in',
  IN_PROGRESS: 'In progress',
  AWAITING_PARTS: 'Awaiting parts',
  QUALITY_CHECK: 'Quality check',
  COMPLETED: 'Completed',
  DELIVERED: 'Delivered',
}
const currency = new Intl.NumberFormat('en-LK', {
  style: 'currency',
  currency: 'LKR',
  maximumFractionDigits: 0,
})
const imageTypes = new Set(['image/jpeg', 'image/png', 'image/gif', 'image/webp'])

async function uploadImage(file: File): Promise<string> {
  if (!imageTypes.has(file.type)) throw new Error('Choose a JPEG, PNG, GIF, or WebP image.')
  if (file.size === 0 || file.size > 5 * 1024 * 1024) throw new Error('Images must be smaller than 5 MB.')
  const base64 = await new Promise<string>((resolve, reject) => {
    const reader = new FileReader()
    reader.onerror = () => reject(new Error('Could not read the selected image.'))
    reader.onload = () => {
      if (typeof reader.result !== 'string') {
        reject(new Error('Could not read the selected image.'))
        return
      }
      const separator = reader.result.indexOf(',')
      if (separator < 0) {
        reject(new Error('Could not encode the selected image.'))
        return
      }
      resolve(reader.result.slice(separator + 1))
    }
    reader.readAsDataURL(file)
  })
  const result = await api<{ url: string }>('/upload', {
    method: 'POST',
    body: JSON.stringify({ filename: file.name, contentType: file.type, base64 }),
  })
  return result.url
}
const dateTime = new Intl.DateTimeFormat('en-LK', {
  day: '2-digit',
  month: 'short',
  hour: '2-digit',
  minute: '2-digit',
})
const auditTimestamp = new Intl.DateTimeFormat('en-LK', {
  year: 'numeric',
  month: 'short',
  day: '2-digit',
  hour: '2-digit',
  minute: '2-digit',
})
const todayLabel = new Intl.DateTimeFormat('en-LK', {
  weekday: 'short',
  day: 'numeric',
  month: 'short',
}).format(new Date())
const currentYear = new Date().getFullYear()
const earliestAppointment = new Date(Date.now() + 60_000).toISOString().slice(0, 16)

function getStoredUser(): User | null {
  const saved = localStorage.getItem('garage_user')
  if (!saved) return null
  try {
    return JSON.parse(saved) as User
  } catch {
    localStorage.removeItem('garage_user')
    return null
  }
}

function initials(name: string) {
  return name
    .split(' ')
    .slice(0, 2)
    .map((word) => word[0])
    .join('')
    .toUpperCase()
}

function loadGarageData() {
  return Promise.all([
    api<Job[]>('/jobs'),
    api<Vehicle[]>('/vehicles'),
    api<Summary>('/dashboard/summary'),
    api<Part[]>('/parts'),
  ])
}

function App() {
  const [user, setUser] = useState<User | null>(getStoredUser)
  const [page, setPage] = useState<Page>('Overview')
  const [jobs, setJobs] = useState<Job[]>([])
  const [vehicles, setVehicles] = useState<Vehicle[]>([])
  const [parts, setParts] = useState<Part[]>([])
  const [summary, setSummary] = useState<Summary>({
    activeJobs: 0,
    completedToday: 0,
    lowStockItems: 0,
    lowStock: [],
    statusBreakdown: [],
  })
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const [modal, setModal] = useState<'vehicle' | 'appointment' | 'part' | 'partUsage' | 'customerVehicle' | null>(null)
  const [jobAction, setJobAction] = useState<{ kind: 'assign' | 'diagnostic'; job: Job } | null>(null)
  const [invoiceJob, setInvoiceJob] = useState<Job | null>(null)
  const [inspectionJob, setInspectionJob] = useState<Job | null>(null)
  const [editingPart, setEditingPart] = useState<Part | null>(null)
  const [photoBusyJobId, setPhotoBusyJobId] = useState<string | null>(null)
  const [selectedCustomerId, setSelectedCustomerId] = useState<string | null>(null)
  const [sidebarOpen, setSidebarOpen] = useState(false)
  const [authNotice, setAuthNotice] = useState('')
  const [authModalMode, setAuthModalMode] = useState<'login' | 'register' | null>(null)
  const [notificationsOpen, setNotificationsOpen] = useState(false)
  const notificationRef = useRef<HTMLDivElement>(null)

  const refresh = useCallback(async () => {
    if (!user) return
    try {
      const [jobData, vehicleData, summaryData, partData] = await loadGarageData()
      setError('')
      setJobs(jobData)
      setVehicles(vehicleData)
      setSummary(summaryData)
      setParts(partData)
    } catch (reason) {
      setError((reason as ApiError).message || 'Could not load garage data. Check the API connection.')
    } finally {
      setLoading(false)
    }
  }, [user])

  useEffect(() => {
    if (!user) return
    let active = true
    void loadGarageData()
      .then(([jobData, vehicleData, summaryData, partData]) => {
        if (!active) return
        setError('')
        setJobs(jobData)
        setVehicles(vehicleData)
        setSummary(summaryData)
        setParts(partData)
      })
      .catch((reason: unknown) => {
        if (active) setError((reason as ApiError).message || 'Could not load garage data. Check the API connection.')
      })
      .finally(() => {
        if (active) setLoading(false)
      })
    return () => { active = false }
  }, [user])

  useEffect(() => {
    if (!user) return
    const interval = window.setInterval(() => {
      if (document.visibilityState === 'visible') void refresh()
    }, 30_000)
    return () => window.clearInterval(interval)
  }, [refresh, user])

  useEffect(() => {
    const expireSession = () => {
      localStorage.removeItem('garage_user')
      setUser(null)
      setJobs([])
      setVehicles([])
      setParts([])
    }
    window.addEventListener('garage:session-expired', expireSession)
    return () => window.removeEventListener('garage:session-expired', expireSession)
  }, [])

  useEffect(() => {
    if (!notificationsOpen) return
    const closeOnOutsideClick = (event: MouseEvent) => {
      if (event.target instanceof Node && !notificationRef.current?.contains(event.target)) {
        setNotificationsOpen(false)
      }
    }
    const closeOnEscape = (event: KeyboardEvent) => {
      if (event.key === 'Escape') setNotificationsOpen(false)
    }
    document.addEventListener('mousedown', closeOnOutsideClick)
    document.addEventListener('keydown', closeOnEscape)
    return () => {
      document.removeEventListener('mousedown', closeOnOutsideClick)
      document.removeEventListener('keydown', closeOnEscape)
    }
  }, [notificationsOpen])

  const roleLabel = user?.role === 'ADMIN' ? 'Administrator'
    : user?.role === 'MECHANIC' ? 'Mechanic'
      : user?.role === 'RECEPTIONIST' ? 'Reception'
        : 'Customer'
  const activeJobs = useMemo(() => jobs.filter((job) => !['COMPLETED', 'DELIVERED'].includes(job.status)), [jobs])
  const notificationItems = useMemo(() => {
    const items: { id: string; title: string; detail: string; at: string; page: Page; tone: string }[] = []
    if (!user) return items
    if (user.role === 'ADMIN') {
      summary.lowStock.forEach((part) => items.push({
        id: `stock-${part.id}`,
        title: part.stockQuantity === 0 ? 'Part out of stock' : 'Low stock alert',
        detail: `${part.name} · ${part.stockQuantity} remaining`,
        at: '',
        page: 'Inventory',
        tone: 'notification-rose',
      }))
    }
    if (user.role === 'ADMIN' || user.role === 'RECEPTIONIST') {
      jobs.filter((job) => job.status === 'PENDING_APPOINTMENT').forEach((job) => items.push({
        id: `appointment-${job.id}`,
        title: 'New appointment request',
        detail: `${job.vehicleLabel} · ${job.requestedService}`,
        at: job.createdAt,
        page: 'Job cards',
        tone: 'notification-gold',
      }))
    } else {
      activeJobs.forEach((job) => items.push({
        id: `job-${job.id}`,
        title: user.role === 'CUSTOMER' ? 'Service status update' : 'Assigned job in progress',
        detail: `${job.vehicleLabel} · ${statusNames[job.status]}`,
        at: job.createdAt,
        page: 'Job cards',
        tone: 'notification-blue',
      }))
    }
    return items.slice(0, 12)
  }, [activeJobs, jobs, summary.lowStock, user])

  async function signOut() {
    const refreshToken = localStorage.getItem('garage_refresh_token')
    if (refreshToken) {
      try {
        await api('/api/auth/logout', {
          method: 'POST',
          auth: false,
          body: JSON.stringify({ refreshToken }),
        })
      } catch {
        setAuthNotice('Could not revoke your refresh session. Please sign in again when online and retry.')
      }
    }
    localStorage.removeItem('garage_user')
    setAuthTokens(null, null)
    setUser(null)
    setPage('Overview')
    setJobs([])
    setVehicles([])
    setParts([])
    setModal(null)
    setJobAction(null)
    setInvoiceJob(null)
    setInspectionJob(null)
    setEditingPart(null)
  }

  const handleError = useCallback((reason: unknown) => {
    setError((reason as ApiError).message || 'Something went wrong. Please try again.')
  }, [])

  async function handleStatus(job: Job, status: JobStatus) {
    try {
      await api<Job>(`/jobs/${job.id}/status`, {
        method: 'PATCH',
        body: JSON.stringify({ status }),
      })
      setNotice(`Job updated to ${statusNames[status].toLowerCase()}.`)
      await refresh()
    } catch (reason) {
      handleError(reason)
    }
  }

  async function handleUploadDamagePhotos(job: Job, files: File[]) {
    setPhotoBusyJobId(job.id)
    let uploaded = 0
    let failed = false
    let failure: unknown
    try {
      for (const file of files) {
        const url = await uploadImage(file)
        await api(`/jobs/${job.id}/damage-photos`, {
          method: 'POST',
          body: JSON.stringify({ url }),
        })
        uploaded += 1
      }
    } catch (reason) {
      failed = true
      failure = reason
    } finally {
      setPhotoBusyJobId(null)
    }
    await refresh()
    if (failed) handleError(failure)
    else setNotice(`${uploaded} damage ${uploaded === 1 ? 'photo' : 'photos'} uploaded.`)
  }

  async function handleRemoveDamagePhoto(job: Job, photoUrl: string) {
    setPhotoBusyJobId(job.id)
    try {
      const imageId = photoUrl.slice(photoUrl.lastIndexOf('/') + 1)
      await api(`/jobs/${job.id}/damage-photos/${encodeURIComponent(imageId)}`, { method: 'DELETE' })
      setNotice('Damage photo removed.')
      await refresh()
    } catch (reason) {
      handleError(reason)
    } finally {
      setPhotoBusyJobId(null)
    }
  }

  if (!user) {
    if (authModalMode || authNotice) {
      return (
        <AuthScreen
          initialMode={authModalMode ?? 'login'}
          notice={authNotice}
          onBack={() => {
            setAuthModalMode(null)
            setAuthNotice('')
          }}
          onAuthenticated={(authenticatedUser, token, refreshToken) => {
            setAuthTokens(token, refreshToken)
            localStorage.setItem('garage_user', JSON.stringify(authenticatedUser))
            setAuthNotice('')
            setAuthModalMode(null)
            setLoading(true)
            setPage('Overview')
            setUser(authenticatedUser)
          }}
        />
      )
    }
    return (
      <LandingPage
        onLogin={() => setAuthModalMode('login')}
        onRegister={() => setAuthModalMode('register')}
      />
    )
  }

  if (user.role === 'CUSTOMER') {
    return <>
      <CustomerDashboard
        user={user}
        vehicles={vehicles}
        jobs={jobs}
        loading={loading}
        error={error}
        notice={notice}
        onClearError={() => setError('')}
        onClearNotice={() => setNotice('')}
        onNotice={setNotice}
        onRefresh={refresh}
        onAddVehicle={() => setModal('vehicle')}
        onRequestService={() => setModal('appointment')}
        onSignOut={signOut}
      />
      {(modal === 'vehicle' || modal === 'appointment') && (
        <DataModal
          kind={modal}
          vehicles={vehicles}
          jobs={jobs}
          parts={parts}
          selectedCustomerId={null}
          onClose={() => setModal(null)}
          onError={handleError}
          onSaved={async (message) => { setModal(null); setNotice(message); await refresh() }}
        />
      )}
    </>
  }

  const pages: { name: Page; icon: typeof LayoutDashboard; count?: number }[] = [
    { name: 'Overview', icon: LayoutDashboard },
    { name: 'Job cards', icon: ClipboardList, count: activeJobs.length },
    { name: 'Vehicles', icon: CarFront },
    { name: 'Inventory', icon: Package },
    ...(user.role === 'ADMIN' || user.role === 'RECEPTIONIST'
      ? [{ name: 'Customers' as Page, icon: UsersRound }]
      : []),
    ...(user.role === 'ADMIN' ? [{ name: 'Team' as Page, icon: UsersRound }] : []),
    ...(user.role === 'ADMIN' ? [{ name: 'Audit Logs' as Page, icon: FileText }] : []),
  ]

  return (
    <div className="app-shell">
      {sidebarOpen && <button className="mobile-scrim" onClick={() => setSidebarOpen(false)} aria-label="Close menu" />}
      <aside className={`sidebar ${sidebarOpen ? 'sidebar-open' : ''}`}>
        <div className="brand-lockup">
          <div className="brand-mark"><Wrench size={20} strokeWidth={2.2} /></div>
          <div>
            <div className="brand-name">THEEKSHANA</div>
            <div className="brand-subtitle">MOTORS · GARAGE</div>
          </div>
          <button className="sidebar-close" onClick={() => setSidebarOpen(false)} aria-label="Close navigation"><X size={18} /></button>
        </div>

        <div className="workspace-label">WORKSPACE</div>
        <nav className="primary-nav" aria-label="Main navigation">
          {pages.map(({ name, icon: Icon, count }) => (
            <button key={name} className={`nav-item ${page === name ? 'nav-item-active' : ''}`} onClick={() => { setPage(name); setSidebarOpen(false) }}>
              <Icon size={18} strokeWidth={1.8} />
              <span>{name}</span>
              {count !== undefined && count > 0 && <span className="nav-count">{count}</span>}
            </button>
          ))}
        </nav>

        <div className="workspace-label nav-section-label">MANAGE</div>
        <nav className="primary-nav" aria-label="Management">
          <button className="nav-item" onClick={() => { setPage('Overview'); setSidebarOpen(false) }}><Activity size={18} strokeWidth={1.8} /><span>Reports & analytics</span></button>
        </nav>

        <div className="sidebar-bottom">
          <div className="help-card">
            <div className="help-icon"><CircleHelp size={17} /></div>
            <div><strong>Need a hand?</strong><span>Our team is here to help.</span></div>
            <ArrowRight size={15} />
          </div>
          <div className="sidebar-user">
            <div className="avatar avatar-sidebar">{initials(user.fullName)}</div>
            <div className="sidebar-user-meta"><strong>{user.fullName}</strong><span>{roleLabel}</span></div>
            <button className="icon-button user-menu-button" title="Sign out" onClick={signOut}><LogOut size={17} /></button>
          </div>
          <div className="sidebar-version">THEEKSHANA MOTORS <span>·</span> v1.0</div>
        </div>
      </aside>

      <main className="main-area">
        <header className="topbar">
          <div className="topbar-left">
            <button className="mobile-menu icon-button" onClick={() => setSidebarOpen(true)} aria-label="Open navigation"><Menu size={21} /></button>
            <div className="breadcrumb"><span>Workspace</span><span className="breadcrumb-slash">/</span><strong>{page}</strong></div>
          </div>
          <div className="topbar-actions">
            <div className="today-label"><CalendarDays size={15} />{todayLabel}</div>
            <div className="notification-wrap" ref={notificationRef}>
              <button className="icon-button notification-button" aria-label="Notifications"
                aria-expanded={notificationsOpen} onClick={() => setNotificationsOpen((open) => !open)}>
                <Bell size={18} />
                {notificationItems.length > 0 && <span className="notification-count">{notificationItems.length}</span>}
              </button>
              {notificationsOpen && <div className="notification-panel" role="dialog" aria-label="Notifications">
                <div className="notification-panel-head"><div><strong>Notifications</strong><span>Live workshop alerts</span></div><button className="icon-button" onClick={() => setNotificationsOpen(false)} aria-label="Close notifications"><X size={16} /></button></div>
                {notificationItems.length ? <div className="notification-list">{notificationItems.map((item) => <button className="notification-item" key={item.id} onClick={() => { setPage(item.page); setNotificationsOpen(false) }}>
                  <span className={`notification-item-icon ${item.tone}`}>{item.page === 'Inventory' ? <Package size={15} /> : <CalendarDays size={15} />}</span>
                  <span className="notification-item-copy"><strong>{item.title}</strong><span>{item.detail}</span><small>{item.at ? dateTime.format(new Date(item.at)) : 'Stock needs attention'}</small></span>
                  <ArrowRight size={14} />
                </button>)}</div> : <div className="notification-empty"><span className="notification-empty-icon"><Check size={17} /></span><strong>All caught up</strong><span>New job and stock alerts will appear here.</span></div>}
                <div className="notification-foot">Updates refresh automatically while this workspace is open.</div>
              </div>}
            </div>
            <div className="topbar-divider" />
            <button className="topbar-profile" onClick={signOut} title="Sign out">
              <div className="avatar avatar-small">{initials(user.fullName)}</div>
              <div className="profile-details"><strong>{user.fullName}</strong><span>{roleLabel}</span></div>
              <ChevronDown size={15} />
            </button>
          </div>
        </header>

        <div className="content-wrap">
          {error && <div className="alert alert-error"><ShieldCheck size={17} /><span>{error}</span><button onClick={() => setError('')} aria-label="Dismiss error"><X size={16} /></button></div>}
          {notice && <div className="alert alert-success"><Check size={17} /><span>{notice}</span><button onClick={() => setNotice('')} aria-label="Dismiss notice"><X size={16} /></button></div>}
          {page === 'Overview' && (
            <Overview
              user={user}
              jobs={jobs}
              vehicles={vehicles}
              summary={summary}
              loading={loading}
              onNavigate={setPage}
              onStatus={handleStatus}
              onAddVehicle={() => setModal('vehicle')}
              onRequestService={() => setModal('appointment')}
              onAddPart={() => setModal('part')}
              onUsePart={() => setModal('partUsage')}
            />
          )}
          {page === 'Job cards' && <JobCards jobs={jobs} user={user} onStatus={handleStatus} loading={loading}
            onAssign={(job) => setJobAction({ kind: 'assign', job })}
            onEditDiagnostic={(job) => setJobAction({ kind: 'diagnostic', job })}
            onCreateInvoice={setInvoiceJob}
            onInspect={setInspectionJob}
            onUploadPhotos={handleUploadDamagePhotos} onRemovePhoto={handleRemoveDamagePhoto}
            photoBusyJobId={photoBusyJobId} />}
          {page === 'Vehicles' && <Vehicles vehicles={vehicles} user={user} onAdd={() => setModal('vehicle')} onBook={() => setModal('appointment')} />}
          {page === 'Inventory' && <Inventory parts={parts} canManage={user.role === 'ADMIN'}
            onAdd={() => setModal('part')} onEdit={setEditingPart} />}
          {page === 'Customers' && (user.role === 'ADMIN' || user.role === 'RECEPTIONIST') && <Customers vehicles={vehicles} onError={handleError} onNotice={setNotice}
            onAddVehicle={(customerId) => { setSelectedCustomerId(customerId); setModal('customerVehicle') }}
            onBookAppointment={() => setModal('appointment')} />}
          {page === 'Team' && user.role === 'ADMIN' && <TeamManagement onError={handleError} onNotice={setNotice} />}
          {page === 'Audit Logs' && user.role === 'ADMIN' && <AuditLogs />}
        </div>
      </main>

      {modal && (
        <DataModal
          kind={modal}
          vehicles={vehicles}
          jobs={jobs}
          parts={parts}
          selectedCustomerId={selectedCustomerId}
          onClose={() => setModal(null)}
          onError={handleError}
          onSaved={async (message) => { setModal(null); setNotice(message); await refresh() }}
        />
      )}
      {jobAction && (
        <JobActionModal
          key={`${jobAction.kind}-${jobAction.job.id}`}
          kind={jobAction.kind}
          job={jobAction.job}
          onClose={() => setJobAction(null)}
          onSaved={async (message) => { setJobAction(null); setNotice(message); await refresh() }}
        />
      )}
      {editingPart && (
        <PartEditModal
          key={editingPart.id}
          part={editingPart}
          onClose={() => setEditingPart(null)}
          onSaved={async (message) => { setEditingPart(null); setNotice(message); await refresh() }}
        />
      )}
      {invoiceJob && (
        <InvoiceCreateModal
          job={invoiceJob}
          onClose={() => setInvoiceJob(null)}
          onSaved={async (message) => { setInvoiceJob(null); setNotice(message); await refresh() }}
        />
      )}
      {inspectionJob && (
        <DviInspectionModal
          key={inspectionJob.id}
          job={inspectionJob}
          onClose={() => setInspectionJob(null)}
          onNotice={setNotice}
        />
      )}
    </div>
  )
}

const landingServices = [
  {
    icon: ShieldCheck,
    tag: 'TRANSPARENCY',
    title: 'Digital Vehicle Inspection',
    description: 'High-resolution fault photography, technician notes, and itemized LKR estimates delivered directly for your approval before work begins.',
  },
  {
    icon: Activity,
    tag: 'TELEMETRY',
    title: 'Real-Time Bay Tracking',
    description: 'Follow every stage from check-in and inspection through repair and quality sign-off with instant portal status notifications.',
  },
  {
    icon: Gauge,
    tag: 'ENGINEERING',
    title: 'OEM-Grade Diagnostics',
    description: 'Precision calibration, ECU telemetry, and mechanical restoration tailored for European, Japanese, and performance drivetrains.',
  },
  {
    icon: Package,
    tag: 'INVENTORY',
    title: 'Verified Parts & Billing',
    description: 'Serialized OEM spare-part allocation linked straight to your job card with clean, itemized digital invoicing.',
  },
] as const

const landingStats = [
  { icon: Gauge, value: '99.4%', label: 'Diagnostic precision', detail: 'OEM-level telemetry verification' },
  { icon: ShieldCheck, value: '100%', label: 'DVI cost approval', detail: 'Zero surprise repairs, ever' },
  { icon: Clock3, value: '15s', label: 'Live portal sync', detail: 'Instant milestone notifications' },
  { icon: Wrench, value: '24/7', label: 'Digital history', detail: 'Full service & invoice archive' },
] as const

const landingFleet = [
  {
    image: fleetGtImg,
    kicker: 'GRAND TOURER CARE',
    title: 'Obsidian Studio Precision',
    caption: 'Climate-controlled inspection bays engineered for flagship coupes and executive sedans.',
  },
  {
    image: fleetBayImg,
    kicker: 'DIAGNOSTIC ARCHITECTURE',
    title: 'Flush-Lift Service Bays',
    caption: 'Low-clearance hydraulic bays paired with digital inspection tablets at every station.',
  },
  {
    image: fleetEngineImg,
    kicker: 'POWERTRAIN CRAFT',
    title: 'Twin-Turbo & Hybrid Mastery',
    caption: 'Cleanroom-grade assembly standards for forced-induction and electrified powertrains.',
  },
] as const

function LandingPage({ onLogin, onRegister }: { onLogin: () => void; onRegister: () => void }) {
  const heroRef = useRef<HTMLElement>(null)
  const { scrollYProgress } = useScroll({
    target: heroRef,
    offset: ['start start', 'end start'],
  })
  const heroStageY = useTransform(scrollYProgress, [0, 1], [0, 90])
  const heroCopyY = useTransform(scrollYProgress, [0, 1], [0, 42])

  return (
    <div className="landing-page" id="home">
      <div className="landing-ambient-glow" aria-hidden="true" />

      <header className="landing-nav">
        <a href="#home" className="landing-brand">
          <span className="landing-brand-mark"><Wrench size={18} strokeWidth={2.2} /></span>
          <span>
            <strong>THEEKSHANA</strong>
            <small>MOTORS · GARAGE</small>
          </span>
        </a>
        <nav className="landing-nav-links" aria-label="Landing navigation">
          <a href="#home">Home</a>
          <a href="#services">Services</a>
          <a href="#about">About</a>
        </nav>
        <div className="landing-nav-actions">
          <button type="button" className="landing-login-button" onClick={onLogin}>
            Client Login <ArrowRight size={15} />
          </button>
        </div>
      </header>

      <section className="landing-hero" ref={heroRef}>
        <div className="landing-hero-inner">
          <motion.div className="landing-hero-copy" style={{ y: heroCopyY }}>
            <motion.div
              className="landing-kicker"
              initial={{ opacity: 0, y: 18 }}
              animate={{ opacity: 1, y: 0 }}
              transition={{ duration: 0.65, ease: 'easeOut' }}
            >
              <span /> BESPOKE AUTOMOTIVE CARE · COLOMBO
            </motion.div>

            <motion.h1
              initial={{ opacity: 0, y: 26 }}
              animate={{ opacity: 1, y: 0 }}
              transition={{ duration: 0.85, delay: 0.12, ease: 'easeOut' }}
            >
              PRECISION IN EVERY PIXEL.{' '}
              <span>PERFORMANCE IN EVERY PART.</span>
            </motion.h1>

            <motion.p
              initial={{ opacity: 0, y: 20 }}
              animate={{ opacity: 1, y: 0 }}
              transition={{ duration: 0.8, delay: 0.24, ease: 'easeOut' }}
            >
              Theekshana Motors unites master mechanical craftsmanship with real-time digital vehicle inspections, live bay telemetry, and effortless client approvals.
            </motion.p>

            <motion.div
              className="landing-hero-actions"
              initial={{ opacity: 0, y: 18 }}
              animate={{ opacity: 1, y: 0 }}
              transition={{ duration: 0.75, delay: 0.36, ease: 'easeOut' }}
            >
              <button type="button" className="landing-cta-gold" onClick={onLogin}>
                Client Login <ArrowRight size={16} />
              </button>
              <a href="#services" className="landing-cta-ghost">
                Explore Services
              </a>
            </motion.div>

            <motion.div
              className="landing-hero-meta"
              initial={{ opacity: 0 }}
              animate={{ opacity: 1 }}
              transition={{ duration: 0.9, delay: 0.48 }}
            >
              <span><ShieldCheck size={14} /> Photo-verified DVI</span>
              <span><Activity size={14} /> Live stage tracking</span>
              <span><Sparkles size={14} /> Concierge billing</span>
            </motion.div>
          </motion.div>

          <motion.div
            className="landing-hero-stage"
            style={{ y: heroStageY }}
            initial={{ opacity: 0, scale: 0.94 }}
            animate={{ opacity: 1, scale: 1 }}
            transition={{ duration: 1.0, delay: 0.18, ease: 'easeOut' }}
          >
            <div className="landing-stage-ring" aria-hidden="true" />
            <Suspense fallback={<div className="landing-stage-loading">Initializing 3D showcase…</div>}>
              <HeroWheel3D />
            </Suspense>
            <div className="landing-stage-caption">
              <span>FORGED ALLOY · CARBON-CERAMIC</span>
              <strong>Interactive 3D Assembly</strong>
            </div>
          </motion.div>
        </div>
      </section>

      <section className="landing-section" id="services">
        <motion.div
          className="landing-section-head"
          initial={{ opacity: 0, y: 28 }}
          whileInView={{ opacity: 1, y: 0 }}
          viewport={{ once: true, amount: 0.3 }}
          transition={{ duration: 0.65, ease: 'easeOut' }}
        >
          <div className="landing-kicker"><span /> OUR SERVICES</div>
          <h2>Engineered for drivers who demand clarity.</h2>
          <p>Every appointment is backed by transparent digital diagnostics and factory-grade workshop discipline.</p>
        </motion.div>

        <div className="landing-services-grid">
          {landingServices.map((service, index) => {
            const Icon = service.icon
            return (
              <motion.article
                key={service.title}
                className="landing-service-card"
                initial={{ opacity: 0, y: 28, scale: 0.98 }}
                whileInView={{ opacity: 1, y: 0, scale: 1 }}
                viewport={{ once: true, amount: 0.25 }}
                transition={{ duration: 0.55, delay: index * 0.08, ease: 'easeOut' }}
              >
                <div className="landing-service-top">
                  <span className="landing-service-icon"><Icon size={19} strokeWidth={1.8} /></span>
                  <span className="landing-service-tag">{service.tag}</span>
                </div>
                <h3>{service.title}</h3>
                <p>{service.description}</p>
              </motion.article>
            )
          })}
        </div>
      </section>

      <section className="landing-section landing-about" id="about">
        <motion.div
          className="landing-about-grid"
          initial={{ opacity: 0, y: 28 }}
          whileInView={{ opacity: 1, y: 0 }}
          viewport={{ once: true, amount: 0.25 }}
          transition={{ duration: 0.65, ease: 'easeOut' }}
        >
          <div className="landing-about-copy">
            <div className="landing-kicker"><span /> WHY CHOOSE US</div>
            <h2>Luxury workshop transparency, built from the bay floor up.</h2>
            <p>
              Traditional garages leave vehicle owners guessing. At Theekshana Motors, technicians document every finding with high-resolution imagery, customers approve repairs on their terms, and live progress milestones update automatically.
            </p>
            <button type="button" className="landing-cta-ghost" onClick={onRegister}>
              Create Client Account <ArrowRight size={15} />
            </button>
          </div>

          <div className="landing-stats-grid">
            {landingStats.map((stat, index) => {
              const Icon = stat.icon
              return (
                <motion.div
                  key={stat.label}
                  className="landing-stat-card"
                  initial={{ opacity: 0, scale: 0.94 }}
                  whileInView={{ opacity: 1, scale: 1 }}
                  viewport={{ once: true, amount: 0.3 }}
                  transition={{ duration: 0.5, delay: index * 0.08, ease: 'easeOut' }}
                >
                  <div className="landing-stat-icon"><Icon size={17} /></div>
                  <strong>{stat.value}</strong>
                  <span>{stat.label}</span>
                  <small>{stat.detail}</small>
                </motion.div>
              )
            })}
          </div>
        </motion.div>
      </section>

      <section className="landing-section" id="fleet">
        <motion.div
          className="landing-section-head"
          initial={{ opacity: 0, y: 28 }}
          whileInView={{ opacity: 1, y: 0 }}
          viewport={{ once: true, amount: 0.3 }}
          transition={{ duration: 0.65, ease: 'easeOut' }}
        >
          <div className="landing-kicker"><span /> GALLERY &amp; STUDIO</div>
          <h2>Inside the Theekshana Motors atelier.</h2>
          <p>Purpose-built service bays designed for precision mechanical care and executive peace of mind.</p>
        </motion.div>

        <div className="landing-fleet-grid">
          {landingFleet.map((item, index) => (
            <motion.article
              key={item.title}
              className="landing-fleet-card"
              initial={{ opacity: 0, y: 30, scale: 0.97 }}
              whileInView={{ opacity: 1, y: 0, scale: 1 }}
              viewport={{ once: true, amount: 0.2 }}
              transition={{ duration: 0.6, delay: index * 0.1, ease: 'easeOut' }}
            >
              <div className="landing-fleet-media">
                <img src={item.image} alt={item.title} loading="lazy" />
              </div>
              <div className="landing-fleet-body">
                <span>{item.kicker}</span>
                <h3>{item.title}</h3>
                <p>{item.caption}</p>
              </div>
            </motion.article>
          ))}
        </div>
      </section>

      <section className="landing-cta-section">
        <motion.div
          className="landing-cta-card"
          initial={{ opacity: 0, y: 26, scale: 0.98 }}
          whileInView={{ opacity: 1, y: 0, scale: 1 }}
          viewport={{ once: true, amount: 0.3 }}
          transition={{ duration: 0.7, ease: 'easeOut' }}
        >
          <div className="landing-kicker"><span /> PRIVATE CLIENT PORTAL</div>
          <h2>Ready for service without the guesswork?</h2>
          <p>Register your vehicle in seconds, review digital inspection reports, and track every repair stage live.</p>
          <div className="landing-cta-buttons">
            <button type="button" className="landing-cta-gold" onClick={onRegister}>
              Get Started <ArrowRight size={16} />
            </button>
            <button type="button" className="landing-cta-ghost" onClick={onLogin}>
              Client Login
            </button>
          </div>
        </motion.div>
      </section>

      <section className="landing-location-section" id="location">
        <motion.div
          className="landing-location-grid"
          initial={{ opacity: 0, y: 28 }}
          whileInView={{ opacity: 1, y: 0 }}
          viewport={{ once: true, amount: 0.25 }}
          transition={{ duration: 0.65, ease: 'easeOut' }}
        >
          <div className="landing-map-frame">
            <iframe
              title="Theekshana Motors workshop location"
              src="https://maps.google.com/maps?q=Theekshana+Motors,+17+Piliyandala+Rd,+Maharagama+10280&t=&z=15&ie=UTF8&iwloc=&output=embed"
              loading="lazy"
              referrerPolicy="no-referrer-when-downgrade"
              allowFullScreen
            />
          </div>

          <div className="landing-location-details">
            <div className="landing-kicker"><span /> VISIT OUR WORKSHOP</div>
            <h2>Visit Theekshana Motors</h2>
            <p>
              Drop by our Maharagama service atelier for diagnostics, scheduled maintenance, or bespoke mechanical consultations.
            </p>

            <div className="landing-location-items">
              <div className="landing-location-item">
                <span className="landing-location-icon"><MapPin size={18} /></span>
                <div>
                  <strong>Address</strong>
                  <span>17 Piliyandala Rd, Maharagama 10280</span>
                </div>
              </div>
              <div className="landing-location-item">
                <span className="landing-location-icon"><Clock3 size={18} /></span>
                <div>
                  <strong>Opening Hours</strong>
                  <span>Mon - Sat: 8:00 AM - 6:00 PM</span>
                </div>
              </div>
              <div className="landing-location-item">
                <span className="landing-location-icon"><Phone size={18} /></span>
                <div>
                  <strong>Contact Number</strong>
                  <span>077 123 4567</span>
                </div>
              </div>
            </div>

            <a
              className="landing-cta-gold"
              href="https://maps.google.com/maps?q=Theekshana+Motors,+17+Piliyandala+Rd,+Maharagama+10280"
              target="_blank"
              rel="noopener noreferrer"
            >
              Get Directions <ArrowUpRight size={16} />
            </a>
          </div>
        </motion.div>
      </section>

      <footer className="landing-footer">
        <span>© {currentYear} Theekshana Motors</span>
        <span>Precision Automotive Care · Colombo, Sri Lanka</span>
      </footer>
    </div>
  )
}

function AuthScreen({
  onAuthenticated,
  notice,
  initialMode = 'login',
  onBack,
}: {
  onAuthenticated: (user: User, token: string, refreshToken: string) => void
  notice: string
  initialMode?: 'login' | 'register'
  onBack?: () => void
}) {
  const [mode, setMode] = useState<'login' | 'register'>(initialMode)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [form, setForm] = useState({ fullName: '', email: '', password: '', phone: '' })

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setBusy(true)
    setError('')
    try {
      const payload = mode === 'login'
        ? { email: form.email, password: form.password }
        : { fullName: form.fullName, email: form.email, password: form.password, phone: form.phone }
      const result = await api<{ accessToken: string; refreshToken: string; user: User }>(`/api/auth/${mode === 'login' ? 'login' : 'register'}`, {
        method: 'POST',
        auth: false,
        body: JSON.stringify(payload),
      })
      onAuthenticated(result.user, result.accessToken, result.refreshToken)
    } catch (reason) {
      setError((reason as ApiError).message || 'Unable to sign in. Please check your details.')
    } finally {
      setBusy(false)
    }
  }

  return (
    <div className="auth-page">
      <div className="auth-topbar">
        <div className="auth-brand"><div className="brand-mark"><Wrench size={20} /></div><div><div className="brand-name">THEEKSHANA</div><div className="brand-subtitle">MOTORS · GARAGE</div></div></div>
        {onBack && <button type="button" className="button button-outline" onClick={onBack}><ChevronLeft size={15} /> Back to showcase</button>}
      </div>
      <div className="auth-layout">
        <section className="auth-story">
          <div className="story-kicker"><span /> WORKSHOP OPERATIONS, REIMAGINED</div>
          <h1>Every repair,<br />running <em>smoothly.</em></h1>
          <p>One calm, clear workspace for your team and every vehicle in your care.</p>
          <div className="story-stats"><div><strong>01</strong><span>Know what's<br />in the workshop</span></div><div><strong>02</strong><span>Keep every<br />customer informed</span></div><div><strong>03</strong><span>Stay ahead of<br />every moving part</span></div></div>
          <div className="story-spark"><Sparkles size={16} /> Built for the people who keep you moving.</div>
        </section>
        <section className="auth-card">
          <div className="auth-card-top"><div className="auth-card-icon"><ShieldCheck size={19} /></div><span>SECURE WORKSPACE</span></div>
          <h2>{mode === 'login' ? 'Welcome back' : 'Create your account'}</h2>
          <p className="auth-intro">{mode === 'login' ? 'Sign in to pick up right where you left off.' : 'Join Theekshana Motors to manage your vehicle services.'}</p>
          {error && <div className="form-error">{error}</div>}
          <form onSubmit={submit} className="auth-form">
            {mode === 'register' && <label>Full name<input required maxLength={100} autoComplete="name" value={form.fullName} onChange={(event) => setForm({ ...form, fullName: event.target.value })} placeholder="Your name" /></label>}
            <label>Email address<input required type="email" autoComplete="email" value={form.email} onChange={(event) => setForm({ ...form, email: event.target.value })} placeholder="you@example.com" /></label>
            {mode === 'register' && <label>Phone number <span className="optional-label">OPTIONAL</span><input type="tel" autoComplete="tel" value={form.phone} onChange={(event) => setForm({ ...form, phone: event.target.value })} placeholder="+94 77 123 4567" /></label>}
            <label>Password<input required minLength={mode === 'register' ? 10 : 1} type="password" autoComplete={mode === 'login' ? 'current-password' : 'new-password'} value={form.password} onChange={(event) => setForm({ ...form, password: event.target.value })} placeholder={mode === 'register' ? 'At least 10 characters' : 'Enter your password'} /></label>
            {mode === 'login' && <div className="forgot-password">Access is managed by your garage administrator.</div>}
            <button className="button button-dark auth-submit" disabled={busy}>{busy ? 'Please wait…' : mode === 'login' ? 'Sign in to workspace' : 'Create customer account'}<ArrowRight size={17} /></button>
          </form>
          <div className="auth-switch">{mode === 'login' ? 'New to Theekshana Motors?' : 'Already have an account?'} <button onClick={() => { setMode(mode === 'login' ? 'register' : 'login'); setError('') }}>{mode === 'login' ? 'Create account' : 'Sign in'}</button></div>
          <div className="auth-footnote"><ShieldCheck size={14} /> Your account is protected with secure sign-in.</div>
        </section>
      </div>
      {notice && <div className="auth-logout-notice">{notice}</div>}
      <footer className="auth-footer"><span>© {currentYear} Theekshana Motors</span><span>Crafted for better workshop days <span className="footer-dot">·</span> Sri Lanka</span></footer>
    </div>
  )
}

function CustomerDashboard({ user, vehicles, jobs, loading, error, notice, onClearError, onClearNotice, onNotice, onRefresh,
  onAddVehicle, onRequestService, onSignOut }: {
  user: User
  vehicles: Vehicle[]
  jobs: Job[]
  loading: boolean
  error: string
  notice: string
  onClearError: () => void
  onClearNotice: () => void
  onNotice: (message: string) => void
  onRefresh: () => Promise<void>
  onAddVehicle: () => void
  onRequestService: () => void
  onSignOut: () => void
}) {
  const [tab, setTab] = useState<'vehicles' | 'history' | 'invoices'>('vehicles')
  const [invoices, setInvoices] = useState<Invoice[]>([])
  const [invoicesLoading, setInvoicesLoading] = useState(false)
  const [invoiceError, setInvoiceError] = useState('')
  const [expandedJobId, setExpandedJobId] = useState<string | null>(null)
  const [inspectionsByJob, setInspectionsByJob] = useState<Record<string, InspectionItem[]>>({})
  const [inspectionLoadingJobId, setInspectionLoadingJobId] = useState<string | null>(null)
  const [inspectionErrorByJob, setInspectionErrorByJob] = useState<Record<string, string>>({})
  const [busyInspectionId, setBusyInspectionId] = useState<string | null>(null)
  const [notifications, setNotifications] = useState<CustomerNotification[]>([])
  const [notificationsLoading, setNotificationsLoading] = useState(true)
  const [notificationsOpen, setNotificationsOpen] = useState(false)
  const notificationRef = useRef<HTMLDivElement>(null)

  const loadInvoices = useCallback(async () => {
    setInvoicesLoading(true)
    setInvoiceError('')
    try {
      setInvoices(await api<Invoice[]>('/invoices'))
    } catch (reason) {
      setInvoiceError((reason as ApiError).message || 'Could not load your invoices.')
    } finally {
      setInvoicesLoading(false)
    }
  }, [])

  const loadNotifications = useCallback(async () => {
    try {
      const result = await api<CustomerNotification[]>('/notifications')
      setNotifications(result)
    } catch {
      // Keep existing notifications if background refresh fails
    } finally {
      setNotificationsLoading(false)
    }
  }, [])

  useEffect(() => {
    void loadNotifications()
    const interval = window.setInterval(() => {
      if (document.visibilityState === 'visible') {
        void loadNotifications()
        void onRefresh()
      }
    }, 15_000)
    return () => window.clearInterval(interval)
  }, [loadNotifications, onRefresh])

  useEffect(() => {
    if (!notificationsOpen) return
    const closeOnOutsideClick = (event: MouseEvent) => {
      if (event.target instanceof Node && !notificationRef.current?.contains(event.target)) {
        setNotificationsOpen(false)
      }
    }
    const closeOnEscape = (event: KeyboardEvent) => {
      if (event.key === 'Escape') setNotificationsOpen(false)
    }
    document.addEventListener('mousedown', closeOnOutsideClick)
    document.addEventListener('keydown', closeOnEscape)
    return () => {
      document.removeEventListener('mousedown', closeOnOutsideClick)
      document.removeEventListener('keydown', closeOnEscape)
    }
  }, [notificationsOpen])

  const unreadCount = useMemo(
    () => notifications.filter((item) => !item.isRead).length,
    [notifications],
  )

  const toggleNotifications = useCallback(async () => {
    const nextOpen = !notificationsOpen
    setNotificationsOpen(nextOpen)
    if (!nextOpen) return
    try {
      const latest = await api<CustomerNotification[]>('/notifications')
      setNotifications(latest)
      setNotificationsLoading(false)
      const unreadItems = latest.filter((item) => !item.isRead)
      if (unreadItems.length > 0) {
        await Promise.allSettled(
          unreadItems.map((item) => api<CustomerNotification>(`/notifications/${item.id}/read`, { method: 'PATCH' })),
        )
        setNotifications((current) => current.map((item) => ({ ...item, isRead: true })))
      }
    } catch {
      // Leave existing notifications visible if refresh fails
    }
  }, [notificationsOpen])

  const toggleJobInspections = useCallback(async (jobId: string) => {
    if (expandedJobId === jobId) {
      setExpandedJobId(null)
      return
    }
    setExpandedJobId(jobId)
    setInspectionLoadingJobId(jobId)
    setInspectionErrorByJob((current) => ({ ...current, [jobId]: '' }))
    try {
      const items = await api<InspectionItem[]>(`/jobs/${jobId}/inspections`)
      setInspectionsByJob((current) => ({ ...current, [jobId]: items }))
    } catch (reason) {
      setInspectionErrorByJob((current) => ({
        ...current,
        [jobId]: (reason as ApiError).message || 'Could not load inspection items.',
      }))
    } finally {
      setInspectionLoadingJobId((current) => (current === jobId ? null : current))
    }
  }, [expandedJobId])

  const decideInspection = useCallback(async (jobId: string, inspectionId: string, status: 'APPROVED' | 'DECLINED') => {
    setBusyInspectionId(inspectionId)
    setInspectionErrorByJob((current) => ({ ...current, [jobId]: '' }))
    try {
      const updated = await api<InspectionItem>(`/inspections/${inspectionId}/status`, {
        method: 'PATCH',
        body: JSON.stringify({ status }),
      })
      setInspectionsByJob((current) => ({
        ...current,
        [jobId]: (current[jobId] ?? []).map((item) => (item.id === inspectionId ? updated : item)),
      }))
      onNotice(status === 'APPROVED' ? 'Inspection item approved.' : 'Inspection item declined.')
    } catch (reason) {
      setInspectionErrorByJob((current) => ({
        ...current,
        [jobId]: (reason as ApiError).message || 'Could not update inspection status.',
      }))
    } finally {
      setBusyInspectionId(null)
    }
  }, [onNotice])

  return <div className="customer-portal">
    <header className="customer-portal-header">
      <div className="customer-portal-brand">
        <span className="brand-mark"><Wrench size={19} /></span>
        <span><strong>THEEKSHANA</strong><small>MOTORS · CUSTOMER PORTAL</small></span>
      </div>
      <div className="customer-portal-account">
        <div className="notification-wrap" ref={notificationRef}>
          <button
            type="button"
            className="icon-button notification-button"
            aria-label="Notifications"
            aria-expanded={notificationsOpen}
            onClick={() => void toggleNotifications()}
          >
            <Bell size={18} />
            {unreadCount > 0 && (
              <span className="customer-notification-badge" aria-label={`${unreadCount} unread notifications`}>
                {unreadCount > 99 ? '99+' : unreadCount}
              </span>
            )}
          </button>
          {notificationsOpen && (
            <div className="notification-panel customer-notification-panel" role="dialog" aria-label="Notifications">
              <div className="notification-panel-head">
                <div><strong>Notifications</strong><span>Vehicle status updates</span></div>
                <button type="button" className="icon-button" onClick={() => setNotificationsOpen(false)} aria-label="Close notifications"><X size={16} /></button>
              </div>
              {notificationsLoading ? (
                <div className="customer-notification-loading">Loading notifications…</div>
              ) : notifications.length ? (
                <div className="notification-list">
                  {notifications.map((item) => (
                    <div className={`customer-notification-item ${!item.isRead ? 'is-unread' : ''}`} key={item.id}>
                      <span className="notification-item-icon notification-gold"><CarFront size={15} /></span>
                      <span className="notification-item-copy">
                        <strong>{item.message}</strong>
                        <small>{dateTime.format(new Date(item.createdAt))}</small>
                      </span>
                    </div>
                  ))}
                </div>
              ) : (
                <div className="notification-empty">
                  <span className="notification-empty-icon"><Check size={17} /></span>
                  <strong>All caught up</strong>
                  <span>You’ll see updates here when your vehicle status changes.</span>
                </div>
              )}
              <div className="notification-foot">Status updates refresh automatically while this portal is open.</div>
            </div>
          )}
        </div>
        <div className="avatar avatar-small">{initials(user.fullName)}</div>
        <span>{user.fullName}</span>
        <button className="button button-outline" onClick={onSignOut}><LogOut size={15} /> Sign out</button>
      </div>
    </header>

    <main className="customer-portal-main">
      {error && <div className="alert alert-error"><ShieldCheck size={17} /><span>{error}</span><button onClick={onClearError} aria-label="Dismiss error"><X size={16} /></button></div>}
      {notice && <div className="alert alert-success"><Check size={17} /><span>{notice}</span><button onClick={onClearNotice} aria-label="Dismiss notice"><X size={16} /></button></div>}
      <section className="customer-portal-heading">
        <div><div className="eyebrow"><span className="eyebrow-line" />YOUR GARAGE</div><h1>Welcome, {user.fullName.split(' ')[0]}<span className="heading-period">.</span></h1><p>Keep track of your vehicles, services, and invoices in one place.</p></div>
        <button className="button button-dark" onClick={onRequestService}><Plus size={16} /> Request a service</button>
      </section>

      <nav className="customer-portal-tabs" role="tablist" aria-label="Customer dashboard">
        <button type="button" role="tab" aria-selected={tab === 'vehicles'} className={tab === 'vehicles' ? 'customer-tab customer-tab-active' : 'customer-tab'} onClick={() => setTab('vehicles')}><CarFront size={16} /> My Vehicles <span>{vehicles.length}</span></button>
        <button type="button" role="tab" aria-selected={tab === 'history'} className={tab === 'history' ? 'customer-tab customer-tab-active' : 'customer-tab'} onClick={() => setTab('history')}><ClipboardList size={16} /> Service History <span>{jobs.length}</span></button>
        <button type="button" role="tab" aria-selected={tab === 'invoices'} className={tab === 'invoices' ? 'customer-tab customer-tab-active' : 'customer-tab'} onClick={() => { setTab('invoices'); void loadInvoices() }}><FileText size={16} /> Invoices <span>{invoices.length}</span></button>
      </nav>

      {tab === 'vehicles' && <section className="customer-portal-section" role="tabpanel">
        <div className="customer-section-heading"><div><h2>My Vehicles</h2><p>Your registered vehicles and current mileage.</p></div><button className="button button-outline" onClick={onAddVehicle}><Plus size={15} /> Add vehicle</button></div>
        {loading ? <div className="loading-state">Loading your vehicles…</div>
          : vehicles.length ? <div className="customer-vehicle-grid">{vehicles.map((vehicle, index) => <article className="customer-vehicle-card" key={vehicle.id}>
            <div className="customer-vehicle-card-top"><span className={`vehicle-large-icon vehicle-icon-${index % 4}`}><CarFront size={22} /></span><span className="vehicle-year">{vehicle.year}</span></div>
            <h3>{vehicle.make} {vehicle.model}</h3><span className="license-plate">{vehicle.licensePlate}</span>
            <div className="customer-vehicle-footer"><span><Gauge size={14} />{vehicle.mileage.toLocaleString()} km</span><button className="text-button" onClick={onRequestService}>Book service <ArrowRight size={14} /></button></div>
          </article>)}</div>
            : <div className="panel page-empty"><div className="empty-icon"><CarFront size={21} /></div><h3>No vehicles registered</h3><p>Add a vehicle to start your service history and request maintenance.</p><button className="button button-dark" onClick={onAddVehicle}><Plus size={16} /> Register a vehicle</button></div>}
      </section>}

      {tab === 'history' && <section className="customer-portal-section" role="tabpanel">
        <div className="customer-section-heading"><div><h2>Service History</h2><p>Past and current work for your vehicles. Click a job to review DVI items.</p></div></div>
        {loading ? <div className="loading-state">Loading service history…</div>
          : jobs.length ? <div className="customer-job-list">{jobs.map((job) => {
            const isExpanded = expandedJobId === job.id
            const items = inspectionsByJob[job.id] ?? []
            const isInspecting = inspectionLoadingJobId === job.id
            const dviError = inspectionErrorByJob[job.id]
            return <article className={`customer-job-card ${isExpanded ? 'customer-job-card-expanded' : ''}`} key={job.id}>
              <button type="button" className="customer-job-toggle" aria-expanded={isExpanded} onClick={() => void toggleJobInspections(job.id)}>
                <div className="customer-job-card-heading"><div><span className="customer-job-vehicle">{job.vehicleLabel}</span><span className="customer-job-id">Job #{job.id.slice(-6).toUpperCase()}</span></div><div className="customer-job-heading-right"><StatusBadge status={job.status} /><ChevronDown size={15} className={`customer-job-chevron ${isExpanded ? 'is-open' : ''}`} /></div></div>
                <p className="customer-job-service">{job.requestedService}</p>
                <div className="customer-job-meta"><span><CalendarDays size={14} />{job.appointmentAt ? dateTime.format(new Date(job.appointmentAt)) : 'Appointment not scheduled'}</span><span>Mechanic: {job.assignedMechanicName || 'Not yet assigned'}</span><span className="customer-job-dvi-hint">Track progress &amp; DVI</span></div>
                {job.diagnosticNote && <div className="customer-job-note"><strong>Diagnostic note</strong><span>{job.diagnosticNote}</span></div>}
                {job.damagePhotos?.length > 0 && <div className="customer-job-photo-list" aria-label="Damage photos">{job.damagePhotos.map((url) => <ImagePreview key={url} url={url} alt="Vehicle damage" className="customer-job-photo" />)}</div>}
              </button>
              {isExpanded && <div className="customer-dvi-section">
                <ServiceProgressStepper status={job.status} inspectionCount={items.length} />
                <div className="customer-dvi-head"><strong>Digital Vehicle Inspection (DVI)</strong><span>{items.length} {items.length === 1 ? 'item' : 'items'}</span></div>
                {dviError && <div className="form-error" role="alert">{dviError}</div>}
                {isInspecting ? <div className="loading-state">Loading inspection items…</div>
                  : items.length ? <div className="dvi-item-list">{items.map((item) => <div className="dvi-item-card" key={item.id}>
                    <div className="dvi-item-media">{item.photoUrl ? <ImagePreview url={item.photoUrl} alt={item.partName} className="dvi-item-photo" /> : <span className="dvi-item-placeholder"><Wrench size={17} /></span>}</div>
                    <div className="dvi-item-body">
                      <div className="dvi-item-top"><strong>{item.partName}</strong><InspectionStatusBadge status={item.status} /></div>
                      {item.description && <p className="dvi-item-desc">{item.description}</p>}
                      <div className="dvi-item-footer">
                        <span className="dvi-item-cost">Estimated cost: <strong>{currency.format(item.estimatedCost)}</strong></span>
                        <div className="dvi-decision-actions">
                          <button type="button" className="button dvi-approve-button" disabled={busyInspectionId === item.id || item.status === 'APPROVED'} onClick={() => void decideInspection(job.id, item.id, 'APPROVED')}><Check size={14} /> Approve</button>
                          <button type="button" className="button dvi-decline-button" disabled={busyInspectionId === item.id || item.status === 'DECLINED'} onClick={() => void decideInspection(job.id, item.id, 'DECLINED')}><X size={14} /> Decline</button>
                        </div>
                      </div>
                    </div>
                  </div>)}</div>
                    : !dviError && <div className="dvi-empty">No inspection items reported for this job yet.</div>}
              </div>}
            </article>
          })}</div>
            : <div className="panel page-empty"><div className="empty-icon"><ClipboardList size={21} /></div><h3>No service history yet</h3><p>Service requests for your vehicles will appear here.</p><button className="button button-dark" onClick={onRequestService}><Plus size={16} /> Request a service</button></div>}
      </section>}

      {tab === 'invoices' && <section className="customer-portal-section" role="tabpanel">
        <div className="customer-section-heading"><div><h2>Invoices</h2><p>Invoices issued for your service jobs.</p></div><button className="button button-outline" onClick={() => void loadInvoices()} disabled={invoicesLoading}><Activity size={15} /> Refresh</button></div>
        {invoiceError && <div className="form-error" role="alert">{invoiceError}</div>}
        {invoicesLoading ? <div className="loading-state">Loading invoices…</div>
          : invoices.length ? <div className="panel customer-invoice-panel"><div className="table-scroll"><table className="data-table customer-invoice-table">
            <thead><tr><th>INVOICE</th><th>SERVICE JOB</th><th>VEHICLE</th><th>AMOUNT</th><th>DATE</th><th>STATUS</th></tr></thead>
            <tbody>{invoices.map((invoice) => {
              const job = jobs.find((item) => item.id === invoice.jobId)
              return <tr key={invoice.id}><td>#{invoice.id.slice(-6).toUpperCase()}</td><td>#{invoice.jobId.slice(-6).toUpperCase()}</td><td>{job?.vehicleLabel ?? 'Vehicle details unavailable'}</td><td>{currency.format(invoice.amount)}</td><td>{dateTime.format(new Date(invoice.invoiceDate))}</td><td><span className={`invoice-status invoice-status-${invoice.status.toLowerCase()}`}>{invoice.status === 'PAID' ? 'Paid' : 'Unpaid'}</span></td></tr>
            })}</tbody>
          </table></div></div>
            : !invoiceError && <div className="panel page-empty"><div className="empty-icon"><FileText size={21} /></div><h3>No invoices yet</h3><p>Invoices issued for your service jobs will appear here.</p></div>}
      </section>}
    </main>
  </div>
}

function Overview(props: {
  user: User
  jobs: Job[]
  vehicles: Vehicle[]
  summary: Summary
  loading: boolean
  onNavigate: (page: Page) => void
  onStatus: (job: Job, status: JobStatus) => void
  onAddVehicle: () => void
  onRequestService: () => void
  onAddPart: () => void
  onUsePart: () => void
}) {
  const { user, jobs, vehicles, summary, loading } = props
  const customer = user.role === 'CUSTOMER'
  const stats = customer
    ? [
      { label: 'My vehicles', value: vehicles.length, hint: 'Registered in your garage', icon: CarFront, tone: 'gold' },
      { label: 'Active services', value: summary.activeJobs, hint: 'Currently in the workshop', icon: Wrench, tone: 'blue' },
      { label: 'Service requests', value: jobs.length, hint: 'Your complete service history', icon: ClipboardList, tone: 'green' },
    ]
    : [
      { label: 'Active job cards', value: summary.activeJobs, hint: 'Across the workshop today', icon: BriefcaseBusiness, tone: 'gold' },
      { label: 'Completed today', value: summary.completedToday, hint: 'Ready for customer handover', icon: Check, tone: 'green' },
      { label: 'Low stock alerts', value: summary.lowStockItems, hint: 'Items at or below reorder level', icon: Package, tone: 'rose' },
      { label: 'Vehicles in care', value: new Set(jobs.filter((job) => !['DELIVERED'].includes(job.status)).map((job) => job.vehicleId)).size, hint: 'Vehicles with active work', icon: CarFront, tone: 'blue' },
    ]
  const chartData = summary.statusBreakdown.map((item) => ({
    name: statusNames[item.status as JobStatus] ?? item.status.replaceAll('_', ' ').toLowerCase(),
    total: item.count,
  }))

  return (
    <>
      <div className="page-heading">
        <div><div className="eyebrow"><span className="eyebrow-line" />{customer ? 'YOUR GARAGE' : 'WORKSHOP PULSE'}</div><h1>{greeting()}, {user.fullName.split(' ')[0]}<span className="heading-period">.</span></h1><p>{customer ? 'Here’s what’s happening with your vehicles.' : 'A clear view of your workshop, right now.'}</p></div>
        <div className="heading-actions">
          {customer || user.role === 'RECEPTIONIST'
            ? <button className="button button-dark" onClick={props.onRequestService}><Plus size={17} />{customer ? ' Request a service' : ' Book appointment'}</button>
            : <button className="button button-dark" onClick={() => props.onNavigate('Job cards')}><ClipboardList size={16} /> View job cards <ArrowRight size={15} /></button>}
        </div>
      </div>

      <section className={`stat-grid ${customer ? 'stat-grid-customer' : ''}`} aria-label="Key metrics">
        {stats.map((stat, index) => {
          const Icon = stat.icon
          return <div className={`stat-card stat-${stat.tone}`} key={stat.label} style={{ animationDelay: `${index * 70}ms` }}>
            <div className="stat-top"><span>{stat.label}</span><span className="stat-icon"><Icon size={18} strokeWidth={1.8} /></span></div>
            <div className="stat-value">{loading ? <span className="skeleton skeleton-number" /> : stat.value}</div>
            <div className="stat-hint"><span className="stat-trend"><ArrowUpRight size={13} /></span>{stat.hint}</div>
          </div>
        })}
      </section>

      <section className="dashboard-grid">
        <div className="panel activity-panel">
          <div className="panel-heading"><div><div className="panel-title">Workshop activity</div><div className="panel-subtitle">A live view of service progress</div></div><button className="text-button" onClick={() => props.onNavigate('Job cards')}>All job cards <ArrowRight size={14} /></button></div>
          <div className="chart-area">
            {chartData.length ? <Suspense fallback={<div className="empty-chart">Loading activity chart…</div>}><StatusChart data={chartData} /></Suspense> : <div className="empty-chart"><div className="empty-icon"><Activity size={20} /></div><strong>No activity to chart yet</strong><span>Job status totals will appear here as work moves through the garage.</span></div>}
          </div>
          <div className="chart-legend"><span><i className="legend-dot dot-blue" />Active work</span><span><i className="legend-dot dot-green" />Ready for handover</span><span className="legend-updated"><Clock3 size={13} /> Updated just now</span></div>
        </div>

        <div className="panel quick-panel">
          <div className="panel-heading"><div><div className="panel-title">Quick actions</div><div className="panel-subtitle">The things you do most</div></div><div className="quick-spark"><Sparkles size={16} /></div></div>
          <div className="quick-list">
            {customer ? <>
              <QuickAction icon={CarFront} title="Add a vehicle" caption="Register another car" onClick={props.onAddVehicle} tone="gold" />
              <QuickAction icon={CalendarDays} title="Book a service" caption="Send a workshop request" onClick={props.onRequestService} tone="blue" />
              <QuickAction icon={ClipboardList} title="Track a repair" caption="Check the latest job status" onClick={() => props.onNavigate('Job cards')} tone="green" />
            </> : <>
              <QuickAction icon={ClipboardList} title="Review job cards" caption={`${summary.activeJobs} jobs need attention`} onClick={() => props.onNavigate('Job cards')} tone="gold" />
              <QuickAction icon={Package} title="Check inventory" caption={summary.lowStockItems ? `${summary.lowStockItems} low-stock alerts` : 'Stock levels look good'} onClick={() => props.onNavigate('Inventory')} tone="blue" />
              {(user.role === 'ADMIN' || user.role === 'MECHANIC') && <QuickAction icon={Wrench} title="Use a spare part" caption="Deduct stock on a job card" onClick={props.onUsePart} tone="green" />}
              {user.role === 'ADMIN' && <QuickAction icon={Plus} title="Add spare part" caption="Update the parts catalog" onClick={props.onAddPart} tone="green" />}
            </>}
          </div>
          <div className="quick-footer"><span className="quick-footer-icon"><Gauge size={14} /></span><span>Your workspace is up to date</span><i /></div>
        </div>
      </section>

      <section className="panel jobs-panel">
        <div className="panel-heading jobs-panel-heading"><div><div className="panel-title">{customer ? 'Your service activity' : 'Active job cards'}</div><div className="panel-subtitle">{customer ? 'Recent updates from the workshop' : 'Keep work moving through the garage'}</div></div><button className="text-button" onClick={() => props.onNavigate('Job cards')}>View all <ArrowRight size={14} /></button></div>
        {jobs.length ? <JobTable jobs={jobs.slice(0, 5)} user={user} onStatus={props.onStatus} /> : <div className="empty-table"><div className="empty-icon"><Wrench size={20} /></div><div><strong>{customer ? 'No service requests yet' : 'The workshop is ready for its first job'}</strong><span>{customer ? 'Register a vehicle and request your first service.' : 'Job cards will show here as customers book in.'}</span></div>{customer && <button className="button button-outline" onClick={props.onRequestService}><Plus size={15} /> Request service</button>}</div>}
      </section>

      {!customer && (
        <section className="bottom-grid">
          <div className="panel fleet-panel"><div className="panel-heading"><div><div className="panel-title">Recently added vehicles</div><div className="panel-subtitle">Vehicles registered with the garage</div></div><button className="text-button" onClick={() => props.onNavigate('Vehicles')}>See all <ArrowRight size={14} /></button></div>
            {vehicles.length ? <div className="compact-vehicle-list">{vehicles.slice(0, 3).map((vehicle) => <VehicleMini key={vehicle.id} vehicle={vehicle} />)}</div> : <div className="mini-empty">No vehicles registered yet.</div>}
          </div>
          {user.role === 'ADMIN' && <div className="panel stock-panel"><div className="panel-heading"><div><div className="panel-title">Stock watch</div><div className="panel-subtitle">Parts close to reorder level</div></div><button className="text-button" onClick={() => props.onNavigate('Inventory')}>Inventory <ArrowRight size={14} /></button></div>
            {summary.lowStock.length ? <div className="stock-watch-list">{summary.lowStock.slice(0, 3).map((part) => <div className="stock-watch-row" key={part.id}><div className="part-dot"><Package size={15} /></div><div className="stock-watch-name"><strong>{part.name}</strong><span>{part.sku}</span></div><span className={`stock-quantity ${part.stockQuantity === 0 ? 'stock-zero' : ''}`}>{part.stockQuantity} left</span></div>)}</div> : <div className="stock-clear"><div className="stock-clear-icon"><Check size={17} /></div><div><strong>All stocked up</strong><span>No items need a reorder right now.</span></div></div>}
          </div>}
        </section>
      )}
    </>
  )
}

function JobCards({ jobs, user, onStatus, loading, onAssign, onEditDiagnostic, onCreateInvoice, onInspect, onUploadPhotos, onRemovePhoto, photoBusyJobId }: {
  jobs: Job[]
  user: User
  onStatus: (job: Job, status: JobStatus) => void
  loading: boolean
  onAssign: (job: Job) => void
  onEditDiagnostic: (job: Job) => void
  onCreateInvoice: (job: Job) => void
  onInspect: (job: Job) => void
  onUploadPhotos: (job: Job, files: File[]) => void
  onRemovePhoto: (job: Job, photoUrl: string) => void
  photoBusyJobId: string | null
}) {
  return <section>
    <div className="page-heading"><div><div className="eyebrow"><span className="eyebrow-line" />SERVICE WORKFLOW</div><h1>{user.role === 'CUSTOMER' ? 'Your service timeline' : 'Job cards'}<span className="heading-period">.</span></h1><p>{user.role === 'CUSTOMER' ? 'Follow every update from check-in through handover.' : 'Track, update, and keep every repair moving.'}</p></div><div className="heading-meta"><span className="online-indicator" />{jobs.length} total records</div></div>
    <div className="panel full-job-panel">
      <div className="panel-heading"><div><div className="panel-title">All job cards</div><div className="panel-subtitle">Appointments and active workshop jobs</div></div><div className="table-tools"><div className="search-box"><Search size={15} /><input placeholder="Search vehicle or service" aria-label="Search job cards" onChange={(event) => {
        const searchTerm = event.target.value.toLowerCase()
        document.querySelectorAll<HTMLTableRowElement>('[data-job-row]').forEach((row) => {
          row.hidden = !row.dataset.search?.includes(searchTerm)
        })
      }} /></div></div></div>
      {loading ? <div className="loading-state">Loading job cards…</div> : jobs.length ? <JobTable jobs={jobs} user={user} onStatus={onStatus}
        onAssign={onAssign} onEditDiagnostic={onEditDiagnostic} onCreateInvoice={onCreateInvoice} onInspect={onInspect} onUploadPhotos={onUploadPhotos}
        onRemovePhoto={onRemovePhoto} photoBusyJobId={photoBusyJobId} expanded /> : <div className="empty-table"><div className="empty-icon"><ClipboardList size={20} /></div><div><strong>No job cards to show</strong><span>Service appointments will appear here when requested.</span></div></div>}
    </div>
  </section>
}

function JobTable({ jobs, user, onStatus, onAssign, onEditDiagnostic, onCreateInvoice, onInspect, onUploadPhotos, onRemovePhoto, photoBusyJobId, expanded = false }: {
  jobs: Job[]
  user: User
  onStatus: (job: Job, status: JobStatus) => void
  onAssign?: (job: Job) => void
  onEditDiagnostic?: (job: Job) => void
  onCreateInvoice?: (job: Job) => void
  onInspect?: (job: Job) => void
  onUploadPhotos?: (job: Job, files: File[]) => void
  onRemovePhoto?: (job: Job, photoUrl: string) => void
  photoBusyJobId?: string | null
  expanded?: boolean
}) {
  const canAssign = expanded && (user.role === 'ADMIN' || user.role === 'RECEPTIONIST')
  const canEditDiagnostic = expanded && (user.role === 'ADMIN' || user.role === 'MECHANIC')
  const canManagePhotos = expanded && user.role !== 'CUSTOMER'
  const canCreateInvoice = expanded && (user.role === 'ADMIN' || user.role === 'RECEPTIONIST')
  const canInspect = expanded && user.role !== 'CUSTOMER'
  return <div className={`table-scroll ${expanded ? 'table-scroll-expanded' : ''}`}><table className={`data-table ${expanded ? 'job-card-table' : ''}`}>
    <thead><tr><th className="job-vehicle-column">VEHICLE / CUSTOMER</th><th className="job-service-column">SERVICE REQUEST</th><th className="job-appointment-column">APPOINTMENT</th><th className="job-status-column">STATUS</th><th className="job-mechanic-column">MECHANIC</th>
      {expanded && <th className="job-diagnostic-column">DIAGNOSTIC NOTE</th>}
      {expanded && <th className="job-photos-column">DAMAGE PHOTOS</th>}
      {(user.role === 'ADMIN' || user.role === 'MECHANIC') && <th className="job-update-column action-heading">UPDATE</th>}
      {(canAssign || canEditDiagnostic || canManagePhotos || canCreateInvoice || canInspect) && <th className="job-actions-column action-heading">ACTIONS</th>}</tr></thead>
    <tbody>{jobs.map((job, index) => <tr key={job.id} data-job-row data-search={`${job.vehicleLabel} ${job.requestedService} ${job.status}`.toLowerCase()}>
      <td className="job-vehicle-column"><div className="vehicle-cell"><div className={`vehicle-icon vehicle-icon-${index % 4}`}><CarFront size={17} /></div><div><strong>{job.vehicleLabel.split(' · ')[0]}</strong><span>{job.vehicleLabel.split(' · ')[1] ?? 'Vehicle'}</span></div></div></td>
      <td className="job-service-column"><span className="service-name">{job.requestedService}</span><span className="service-id">#{job.id.slice(-6).toUpperCase()}</span></td>
      <td className="job-appointment-column"><div className="appointment-cell"><CalendarDays size={14} /><span>{job.appointmentAt ? dateTime.format(new Date(job.appointmentAt)) : 'Not scheduled'}</span></div></td>
      <td className="job-status-column"><StatusBadge status={job.status} /></td>
      <td className="job-mechanic-column"><span className="job-mechanic-name">{job.assignedMechanicName || 'Unassigned'}</span></td>
      {expanded && <td className="diagnostic-cell job-diagnostic-column">
        <span>{job.diagnosticNote?.trim() || 'No diagnostic note'}</span>
        {job.diagnosticNoteUpdatedAt && <small>Updated {dateTime.format(new Date(job.diagnosticNoteUpdatedAt))} · by {job.diagnosticNoteUpdatedBy}</small>}
      </td>}
      {expanded && <td className="damage-photo-cell job-photos-column">
        {job.damagePhotos?.length
          ? <div className="damage-photo-list">{job.damagePhotos.map((photoUrl) => <div className="damage-photo" key={photoUrl}>
            <ImagePreview url={photoUrl} alt="Job damage" className="damage-photo-image" />
            {canManagePhotos && <button className="photo-remove-button" type="button" disabled={photoBusyJobId === job.id}
              onClick={() => onRemovePhoto?.(job, photoUrl)} aria-label="Remove damage photo" title="Remove photo"><X size={12} /></button>}
          </div>)}</div>
          : <span className="no-photos">No photos</span>}
      </td>}
      {(user.role === 'ADMIN' || user.role === 'MECHANIC') && <td className="action-cell job-update-column"><select aria-label={`Update status for ${job.vehicleLabel}`} value={job.status} onChange={(event) => onStatus(job, event.target.value as JobStatus)}>{Object.entries(statusNames).map(([status, name]) => <option key={status} value={status}>{name}</option>)}</select></td>}
      {(canAssign || canEditDiagnostic || canManagePhotos || canCreateInvoice || canInspect) && <td className="action-cell job-actions-column">
        <details className="job-actions-menu">
          <summary aria-label={`Actions for ${job.vehicleLabel}`} title="Actions"><MoreHorizontal size={18} /></summary>
          <div className="job-actions-dropdown" role="menu">
            {canInspect && <button type="button" className="job-action-option" role="menuitem" onClick={(event) => {
              event.currentTarget.closest('details')?.removeAttribute('open')
              onInspect?.(job)
            }}><ShieldCheck size={14} />DVI / Inspections</button>}
            {canAssign && <button type="button" className="job-action-option" role="menuitem" onClick={(event) => {
              event.currentTarget.closest('details')?.removeAttribute('open')
              onAssign?.(job)
            }}><UsersRound size={14} />Assign Mechanic</button>}
            {canEditDiagnostic && <button type="button" className="job-action-option" role="menuitem" onClick={(event) => {
              event.currentTarget.closest('details')?.removeAttribute('open')
              onEditDiagnostic?.(job)
            }}><Pencil size={14} />Edit Diagnostic Note</button>}
            {canCreateInvoice && <button type="button" className="job-action-option" role="menuitem" onClick={(event) => {
              event.currentTarget.closest('details')?.removeAttribute('open')
              onCreateInvoice?.(job)
            }}><FileText size={14} />Create Invoice</button>}
            {canManagePhotos && <label className={`job-action-option ${photoBusyJobId === job.id ? 'is-disabled' : ''}`} role="menuitem">
              <Plus size={14} />{photoBusyJobId === job.id ? 'Uploading…' : 'Upload Damage Photo'}
              <input type="file" accept="image/jpeg,image/png,image/gif,image/webp" multiple disabled={photoBusyJobId === job.id}
                aria-label={`Upload damage photo for ${job.vehicleLabel}`}
                onChange={(event) => {
                  const files = Array.from(event.currentTarget.files ?? [])
                  event.currentTarget.value = ''
                  event.currentTarget.closest('details')?.removeAttribute('open')
                  if (files.length) onUploadPhotos?.(job, files)
                }} />
            </label>}
          </div>
        </details>
      </td>}
    </tr>)}</tbody>
  </table></div>
}

const trackingSteps = [
  { key: 'checked_in', label: 'Checked In' },
  { key: 'inspecting', label: 'Inspecting' },
  { key: 'repairing', label: 'Repairing' },
  { key: 'ready', label: 'Ready' },
  { key: 'completed', label: 'Completed' },
] as const

function ServiceProgressStepper({ status, inspectionCount }: { status: JobStatus; inspectionCount: number }) {
  const activeIndex = status === 'PENDING_APPOINTMENT' ? -1
    : status === 'CHECKED_IN' ? (inspectionCount > 0 ? 1 : 0)
      : status === 'IN_PROGRESS' || status === 'AWAITING_PARTS' ? 2
        : status === 'QUALITY_CHECK' ? 3
          : 4

  const statusNote = status === 'PENDING_APPOINTMENT' ? 'Appointment requested · awaiting check-in'
    : status === 'AWAITING_PARTS' ? 'Waiting on replacement parts'
      : status === 'QUALITY_CHECK' ? 'Final quality inspection underway'
        : status === 'COMPLETED' ? 'Service complete · ready for handover'
          : status === 'DELIVERED' ? 'Vehicle handed over'
            : null

  return (
    <div className="service-stepper" aria-label="Service progress tracker">
      <div className="service-stepper-head">
        <strong>Service Progress</strong>
        {statusNote && <span>{statusNote}</span>}
      </div>
      <ol className="service-stepper-track">
        {trackingSteps.map((step, index) => {
          const isCompleted = activeIndex > index || (status === 'DELIVERED' && index === trackingSteps.length - 1)
          const isCurrent = activeIndex === index && status !== 'DELIVERED'
          return (
            <li
              key={step.key}
              className={`service-step ${isCompleted ? 'is-completed' : ''} ${isCurrent ? 'is-current' : ''}`}
              aria-current={isCurrent ? 'step' : undefined}
            >
              <div className="service-step-node">
                {isCompleted ? <Check size={12} strokeWidth={2.5} /> : <span>{index + 1}</span>}
              </div>
              <span className="service-step-label">{step.label}</span>
            </li>
          )
        })}
      </ol>
    </div>
  )
}

function StatusBadge({ status }: { status: JobStatus }) {
  return <span className={`status-badge status-${status.toLowerCase()}`}><i />{statusNames[status]}</span>
}

function InspectionStatusBadge({ status }: { status: InspectionStatus }) {
  return <span className={`status-badge inspection-status-${status.toLowerCase()}`}><i />{status}</span>
}

function ImagePreview({ url, alt, className }: { url: string; alt: string; className: string }) {
  const isDataUri = url.startsWith('data:')
  const [src, setSrc] = useState('')
  const [failed, setFailed] = useState(false)

  useEffect(() => {
    if (isDataUri) return
    let active = true
    void api<string>(url)
      .then((dataUri) => { if (active) setSrc(dataUri) })
      .catch(() => { if (active) setFailed(true) })
    return () => { active = false }
  }, [isDataUri, url])

  if (isDataUri) return <img className={className} src={url} alt={alt} />
  if (failed) return <span className={`${className} image-unavailable`}>Image unavailable</span>
  return src ? <img className={className} src={src} alt={alt} /> : <span className={`${className} image-loading`}>Loading…</span>
}

function ImagePicker({ imageUrl, uploading, error, onSelect, onRemove, label = 'Part image' }: {
  imageUrl: string | null
  uploading: boolean
  error: string
  onSelect: (file: File) => void
  onRemove: () => void
  label?: string
}) {
  return <div className="image-upload-panel">
    <span className="image-upload-title">{label} <small>OPTIONAL</small></span>
    {imageUrl
      ? <ImagePreview key={imageUrl} url={imageUrl} alt="Spare part preview" className="part-image-preview" />
      : <div className="image-upload-empty"><Package size={18} /><span>No image selected</span></div>}
    <div className="image-upload-actions">
      <label className={`button button-quiet photo-upload-button ${uploading ? 'is-disabled' : ''}`}>
        <Plus size={14} /> {uploading ? 'Uploading…' : 'Choose image'}
        <input type="file" accept="image/jpeg,image/png,image/gif,image/webp" disabled={uploading}
          onChange={(event) => {
            const file = event.currentTarget.files?.[0]
            event.currentTarget.value = ''
            if (file) onSelect(file)
          }} />
      </label>
      {imageUrl && <button type="button" className="button button-quiet" onClick={onRemove} disabled={uploading}>Remove image</button>}
    </div>
    {error && <span className="image-upload-error" role="alert">{error}</span>}
    <small className="image-upload-help">JPEG, PNG, GIF, or WebP · maximum 5 MB</small>
  </div>
}

function Vehicles({ vehicles, user, onAdd, onBook }: { vehicles: Vehicle[]; user: User; onAdd: () => void; onBook: () => void }) {
  return <section>
    <div className="page-heading"><div><div className="eyebrow"><span className="eyebrow-line" />GARAGE DIRECTORY</div><h1>{user.role === 'CUSTOMER' ? 'Your vehicles' : 'Vehicles'}<span className="heading-period">.</span></h1><p>{user.role === 'CUSTOMER' ? 'All your registered vehicles, together in one place.' : 'A complete record of the vehicles in your care.'}</p></div>{user.role === 'CUSTOMER' && <button className="button button-dark" onClick={onAdd}><Plus size={17} /> Add vehicle</button>}</div>
    {vehicles.length ? <div className="vehicle-grid">{vehicles.map((vehicle, index) => <article className="vehicle-card" key={vehicle.id}><div className="vehicle-card-top"><div className={`vehicle-large-icon vehicle-icon-${index % 4}`}><CarFront size={22} /></div><span className="vehicle-year">{vehicle.year}</span></div><h3>{vehicle.make} {vehicle.model}</h3><div className="license-plate">{vehicle.licensePlate}</div><div className="vehicle-card-footer"><span><Gauge size={14} />{vehicle.mileage.toLocaleString()} km</span>{user.role === 'CUSTOMER' && <button className="vehicle-book-button" onClick={onBook}>Book service <ArrowRight size={14} /></button>}</div></article>)}</div> : <div className="panel page-empty"><div className="empty-icon"><CarFront size={21} /></div><h3>No vehicles registered</h3><p>{user.role === 'CUSTOMER' ? 'Add a vehicle to start your service history and request maintenance.' : 'Customer vehicles will appear here after registration.'}</p>{user.role === 'CUSTOMER' && <button className="button button-dark" onClick={onAdd}><Plus size={16} /> Register a vehicle</button>}</div>}
  </section>
}

function Customers({ vehicles, onError, onNotice, onAddVehicle, onBookAppointment }: {
  vehicles: Vehicle[]
  onError: (reason: unknown) => void
  onNotice: (message: string) => void
  onAddVehicle: (customerId: string) => void
  onBookAppointment: () => void
}) {
  const [customers, setCustomers] = useState<CustomerAccount[]>([])
  const [loading, setLoading] = useState(true)
  const [showForm, setShowForm] = useState(false)
  const [busy, setBusy] = useState(false)
  const [form, setForm] = useState({ fullName: '', email: '', temporaryPassword: '', phone: '' })

  const loadCustomers = useCallback(async () => {
    try {
      setCustomers(await api<CustomerAccount[]>('/users/customers'))
    } catch (reason) {
      onError(reason)
    } finally {
      setLoading(false)
    }
  }, [onError])

  useEffect(() => {
    let active = true
    void api<CustomerAccount[]>('/users/customers')
      .then((result) => { if (active) setCustomers(result) })
      .catch((reason: unknown) => { if (active) onError(reason) })
      .finally(() => { if (active) setLoading(false) })
    return () => { active = false }
  }, [onError])

  async function createCustomer(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setBusy(true)
    try {
      await api('/users/customers', { method: 'POST', body: JSON.stringify(form) })
      setForm({ fullName: '', email: '', temporaryPassword: '', phone: '' })
      setShowForm(false)
      onNotice('Customer account created.')
      await loadCustomers()
    } catch (reason) {
      onError(reason)
    } finally {
      setBusy(false)
    }
  }

  return <section>
    <div className="page-heading"><div><div className="eyebrow"><span className="eyebrow-line" />FRONT DESK</div><h1>Customers<span className="heading-period">.</span></h1><p>Manage customer accounts, vehicle records, and service bookings.</p></div><div className="heading-actions"><button className="button button-outline" onClick={onBookAppointment}><CalendarDays size={16} /> Book appointment</button><button className="button button-dark" onClick={() => setShowForm((open) => !open)}><UserPlus size={16} /> Add customer</button></div></div>
    {showForm && <div className="panel management-form-panel"><div className="management-form-heading"><div><div className="panel-title">Create customer account</div><div className="panel-subtitle">A temporary password is required; share it with the customer securely.</div></div><button className="icon-button" onClick={() => setShowForm(false)} aria-label="Close customer form"><X size={17} /></button></div><form className="management-form" onSubmit={createCustomer}>
      <label className="field-label">Full name<input required maxLength={100} value={form.fullName} onChange={(event) => setForm({ ...form, fullName: event.target.value })} /></label>
      <label className="field-label">Email<input required type="email" maxLength={254} value={form.email} onChange={(event) => setForm({ ...form, email: event.target.value })} /></label>
      <label className="field-label">Temporary password<input required type="password" minLength={10} maxLength={72} value={form.temporaryPassword} onChange={(event) => setForm({ ...form, temporaryPassword: event.target.value })} /></label>
      <label className="field-label">Phone <span className="optional-label">OPTIONAL</span><input type="tel" maxLength={30} value={form.phone} onChange={(event) => setForm({ ...form, phone: event.target.value })} /></label>
      <button className="button button-dark" disabled={busy}>{busy ? 'Creating…' : 'Create customer'}<ArrowRight size={15} /></button>
    </form></div>}
    <div className="panel customer-list-panel"><div className="panel-heading"><div><div className="panel-title">Customer directory</div><div className="panel-subtitle">{customers.length} active customer accounts</div></div><div className="customer-total"><UsersRound size={15} />{customers.length}</div></div>
      {loading ? <div className="loading-state">Loading customers…</div> : customers.length ? <div className="table-scroll"><table className="data-table customer-table"><thead><tr><th>CUSTOMER</th><th>CONTACT</th><th>VEHICLES</th><th>ACTIONS</th></tr></thead><tbody>{customers.map((customer) => {
        const ownedVehicles = vehicles.filter((vehicle) => vehicle.ownerId === customer.id)
        return <tr key={customer.id}><td><div className="customer-name-cell"><div className="avatar customer-avatar">{initials(customer.fullName)}</div><div><strong>{customer.fullName}</strong><span>{customer.email}</span></div></div></td><td><span className="customer-contact">{customer.phone ? <><Phone size={13} />{customer.phone}</> : <><Mail size={13} />{customer.email}</>}</span></td><td>{ownedVehicles.length} {ownedVehicles.length === 1 ? 'vehicle' : 'vehicles'}</td><td><div className="customer-actions"><button className="button button-quiet" onClick={() => onAddVehicle(customer.id)}><Plus size={14} /> Vehicle</button><button className="button button-quiet" onClick={onBookAppointment}><CalendarDays size={14} /> Book</button></div></td></tr>
      })}</tbody></table></div> : <div className="empty-table"><div className="empty-icon"><UsersRound size={20} /></div><div><strong>No customer accounts yet</strong><span>Add a customer account to register vehicles or book appointments.</span></div></div>}
    </div>
    <div className="customer-page-foot"><ShieldCheck size={14} /> Customer accounts are created with a temporary password. Share it directly and securely.</div>
  </section>
}

function TeamManagement({ onError, onNotice }: { onError: (reason: unknown) => void; onNotice: (message: string) => void }) {
  const [staff, setStaff] = useState<StaffAccount[]>([])
  const [loading, setLoading] = useState(true)
  const [busy, setBusy] = useState(false)
  const [form, setForm] = useState({
    fullName: '',
    email: '',
    temporaryPassword: '',
    phone: '',
    role: 'MECHANIC' as StaffAccount['role'],
  })

  const loadStaff = useCallback(async () => {
    try {
      setStaff(await api<StaffAccount[]>('/users/staff'))
    } catch (reason) {
      onError(reason)
    } finally {
      setLoading(false)
    }
  }, [onError])

  useEffect(() => {
    let active = true
    void api<StaffAccount[]>('/users/staff')
      .then((result) => { if (active) setStaff(result) })
      .catch((reason: unknown) => { if (active) onError(reason) })
      .finally(() => { if (active) setLoading(false) })
    return () => { active = false }
  }, [onError])

  async function createStaff(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setBusy(true)
    try {
      await api('/users/staff', { method: 'POST', body: JSON.stringify(form) })
      setForm({ fullName: '', email: '', temporaryPassword: '', phone: '', role: 'MECHANIC' })
      onNotice(`${form.role === 'MECHANIC' ? 'Mechanic' : 'Reception'} account created.`)
      await loadStaff()
    } catch (reason) {
      onError(reason)
    } finally {
      setBusy(false)
    }
  }

  return <section>
    <div className="page-heading"><div><div className="eyebrow"><span className="eyebrow-line" />PEOPLE & ACCESS</div><h1>Team accounts<span className="heading-period">.</span></h1><p>Create staff logins with workshop-specific permissions.</p></div><div className="heading-meta"><span className="online-indicator" />{staff.length} active staff</div></div>
    <div className="team-layout">
      <div className="panel team-create-panel"><div className="panel-heading"><div><div className="panel-title">Add a staff member</div><div className="panel-subtitle">Temporary passwords require at least 10 characters.</div></div><span className="team-form-icon"><UserPlus size={17} /></span></div>
        <form className="team-form" onSubmit={createStaff}>
          <label className="field-label">Account type<select value={form.role} onChange={(event) => setForm({ ...form, role: event.target.value as StaffAccount['role'] })}><option value="MECHANIC">Mechanic</option><option value="RECEPTIONIST">Reception</option></select></label>
          <label className="field-label">Full name<input required maxLength={100} value={form.fullName} onChange={(event) => setForm({ ...form, fullName: event.target.value })} /></label>
          <label className="field-label">Email<input required type="email" maxLength={254} value={form.email} onChange={(event) => setForm({ ...form, email: event.target.value })} /></label>
          <label className="field-label">Temporary password<input required type="password" minLength={10} maxLength={72} value={form.temporaryPassword} onChange={(event) => setForm({ ...form, temporaryPassword: event.target.value })} /></label>
          <label className="field-label">Phone <span className="optional-label">OPTIONAL</span><input type="tel" maxLength={30} value={form.phone} onChange={(event) => setForm({ ...form, phone: event.target.value })} /></label>
          <div className="team-role-note">{form.role === 'MECHANIC' ? 'Mechanics can update assigned jobs, log diagnostics, and issue parts.' : 'Reception can manage customers, vehicles, and appointments; they cannot change job stages or inventory.'}</div>
          <button className="button button-dark" disabled={busy}>{busy ? 'Creating account…' : 'Create account'}<ArrowRight size={15} /></button>
        </form>
      </div>
      <div className="panel team-list-panel"><div className="panel-heading"><div><div className="panel-title">Active staff</div><div className="panel-subtitle">Workshop and front-desk access</div></div><div className="customer-total"><UsersRound size={15} />{staff.length}</div></div>
        {loading ? <div className="loading-state">Loading staff…</div> : staff.length ? <div className="staff-list">{staff.map((account) => <div className="staff-row" key={account.id}><div className={`avatar staff-avatar ${account.role === 'RECEPTIONIST' ? 'staff-avatar-reception' : ''}`}>{initials(account.fullName)}</div><div className="staff-details"><strong>{account.fullName}</strong><span>{account.email}{account.phone ? ` · ${account.phone}` : ''}</span></div><span className={`role-chip ${account.role === 'RECEPTIONIST' ? 'role-chip-reception' : ''}`}>{account.role === 'MECHANIC' ? 'Mechanic' : 'Reception'}</span></div>)}</div> : <div className="empty-table"><div className="empty-icon"><UsersRound size={20} /></div><div><strong>No staff accounts yet</strong><span>Create mechanic and reception logins here.</span></div></div>}
        <div className="team-security-note"><ShieldCheck size={15} /><span>Passwords are hashed before storage. Staff cannot create or promote accounts.</span></div>
      </div>
    </div>
  </section>
}

function Inventory({ parts, canManage, onAdd, onEdit }: {
  parts: Part[]
  canManage: boolean
  onAdd: () => void
  onEdit: (part: Part) => void
}) {
  const [search, setSearch] = useState('')
  const low = parts.filter((part) => part.lowStock).length
  const visibleParts = parts.filter((part) =>
    `${part.name} ${part.sku}`.toLowerCase().includes(search.trim().toLowerCase()))
  return <section>
    <div className="page-heading"><div><div className="eyebrow"><span className="eyebrow-line" />PARTS & SUPPLIES</div><h1>Inventory<span className="heading-period">.</span></h1><p>Stay on top of the parts that keep the workshop moving.</p></div>{canManage && <button className="button button-dark" onClick={onAdd}><Plus size={17} /> Add spare part</button>}</div>
    <div className="inventory-overview"><div className="inventory-stat"><span className="inventory-stat-icon inventory-icon-blue"><Package size={17} /></span><div><strong>{parts.length}</strong><span>Catalog items</span></div></div><div className="inventory-stat"><span className="inventory-stat-icon inventory-icon-rose"><Bell size={17} /></span><div><strong>{low}</strong><span>Low stock alerts</span></div></div><div className="inventory-stat"><span className="inventory-stat-icon inventory-icon-green"><ArrowDownRight size={17} /></span><div><strong>{parts.reduce((sum, part) => sum + part.stockQuantity, 0)}</strong><span>Units on hand</span></div></div></div>
    <div className="panel full-job-panel"><div className="panel-heading"><div><div className="panel-title">Spare parts catalog</div><div className="panel-subtitle">Live stock levels and unit prices · LKR</div></div><div className="search-box"><Search size={15} /><input placeholder="Find a part" aria-label="Search parts" value={search} onChange={(event) => setSearch(event.target.value)} /></div></div>
      {visibleParts.length ? <div className="table-scroll"><table className="data-table parts-table"><thead><tr><th>PART / SKU</th><th>CATEGORY</th><th>UNIT PRICE</th><th>IN STOCK</th><th>REORDER AT</th><th>STATUS</th>{canManage && <th>ACTIONS</th>}</tr></thead><tbody>{visibleParts.map((part) => <tr key={part.id} data-part-row data-search={`${part.name} ${part.sku} ${part.category}`.toLowerCase()}><td><div className="part-name-cell"><div className="part-dot">{part.imageUrl ? <ImagePreview url={part.imageUrl} alt={part.name} className="part-thumbnail" /> : <Package size={15} />}</div><div><strong>{part.name}</strong><span>{part.sku}</span></div></div></td><td>{part.category}</td><td>{currency.format(part.unitPrice)}</td><td><strong className={part.lowStock ? 'stock-low' : ''}>{part.stockQuantity}</strong></td><td>{part.reorderLevel}</td><td>{part.lowStock ? <span className="stock-alert"><i />Reorder soon</span> : <span className="stock-ok"><Check size={13} />Healthy</span>}</td>{canManage && <td className="action-cell"><button className="button button-quiet" onClick={() => onEdit(part)}><Pencil size={14} /> Edit</button></td>}</tr>)}</tbody></table></div>
        : parts.length ? <div className="empty-table"><div><strong>No matching parts</strong><span>Try a different name or SKU.</span></div></div>
          : <div className="empty-table"><div className="empty-icon"><Package size={20} /></div><div><strong>Your catalog is ready to build</strong><span>Add spare parts to track quantities, prices, and low-stock alerts.</span></div>{canManage && <button className="button button-outline" onClick={onAdd}><Plus size={15} /> Add first part</button>}</div>}
    </div>
  </section>
}

function VehicleMini({ vehicle }: { vehicle: Vehicle }) {
  return <div className="compact-vehicle-row"><div className="vehicle-mini-icon"><CarFront size={16} /></div><div><strong>{vehicle.make} {vehicle.model}</strong><span>{vehicle.licensePlate}</span></div><span className="mini-vehicle-year">{vehicle.year}</span></div>
}

function QuickAction({ icon: Icon, title, caption, onClick, tone }: { icon: typeof Plus; title: string; caption: string; onClick: () => void; tone: string }) {
  return <button className="quick-action" onClick={onClick}><span className={`quick-action-icon quick-${tone}`}><Icon size={17} /></span><span className="quick-action-copy"><strong>{title}</strong><span>{caption}</span></span><ArrowRight className="quick-arrow" size={16} /></button>
}

function DviInspectionModal({ job, onClose, onNotice }: {
  job: Job
  onClose: () => void
  onNotice: (message: string) => void
}) {
  const [items, setItems] = useState<InspectionItem[]>([])
  const [loading, setLoading] = useState(true)
  const [loadError, setLoadError] = useState('')
  const [partName, setPartName] = useState('')
  const [description, setDescription] = useState('')
  const [estimatedCost, setEstimatedCost] = useState('')
  const [photoUrl, setPhotoUrl] = useState<string | null>(null)
  const [uploadingImage, setUploadingImage] = useState(false)
  const [imageError, setImageError] = useState('')
  const [busy, setBusy] = useState(false)
  const [submitError, setSubmitError] = useState('')

  useEffect(() => {
    let active = true
    void api<InspectionItem[]>(`/jobs/${job.id}/inspections`)
      .then((result) => { if (active) setItems(result) })
      .catch((reason: unknown) => {
        if (active) setLoadError((reason as ApiError).message || 'Could not load inspection items.')
      })
      .finally(() => { if (active) setLoading(false) })
    return () => { active = false }
  }, [job.id])

  async function selectPhoto(file: File) {
    setUploadingImage(true)
    setImageError('')
    try {
      setPhotoUrl(await uploadImage(file))
    } catch (reason) {
      setImageError(reason instanceof Error ? reason.message : 'Could not upload this image.')
    } finally {
      setUploadingImage(false)
    }
  }

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setBusy(true)
    setSubmitError('')
    try {
      const created = await api<InspectionItem>(`/jobs/${job.id}/inspections`, {
        method: 'POST',
        body: JSON.stringify({
          partName,
          description,
          photoUrl,
          estimatedCost: Number(estimatedCost),
        }),
      })
      setItems((current) => [created, ...current])
      setPartName('')
      setDescription('')
      setEstimatedCost('')
      setPhotoUrl(null)
      onNotice('DVI inspection item added.')
    } catch (reason) {
      setSubmitError((reason as ApiError).message || 'Could not add inspection item.')
    } finally {
      setBusy(false)
    }
  }

  return <div className="modal-backdrop" onMouseDown={(event) => { if (event.target === event.currentTarget) onClose() }}>
    <section className="modal-card modal-card-wide" role="dialog" aria-modal="true" aria-labelledby="dvi-modal-title">
      <div className="modal-heading">
        <div>
          <div className="eyebrow"><span className="eyebrow-line" />DIGITAL VEHICLE INSPECTION</div>
          <h2 id="dvi-modal-title">DVI / Inspections</h2>
        </div>
        <button className="icon-button" onClick={onClose} aria-label="Close"><X size={19} /></button>
      </div>
      <div className="modal-hint"><strong>{job.vehicleLabel}</strong> · {job.requestedService}</div>

      <div className="dvi-modal-section">
        <div className="dvi-modal-subhead"><strong>Recorded inspection items</strong><span>{items.length}</span></div>
        {loadError && <div className="form-error" role="alert">{loadError}</div>}
        {loading ? <div className="loading-state">Loading inspection items…</div>
          : items.length ? <div className="dvi-item-list">{items.map((item) => <div className="dvi-item-card" key={item.id}>
            <div className="dvi-item-media">{item.photoUrl ? <ImagePreview url={item.photoUrl} alt={item.partName} className="dvi-item-photo" /> : <span className="dvi-item-placeholder"><Wrench size={17} /></span>}</div>
            <div className="dvi-item-body">
              <div className="dvi-item-top"><strong>{item.partName}</strong><InspectionStatusBadge status={item.status} /></div>
              {item.description && <p className="dvi-item-desc">{item.description}</p>}
              <div className="dvi-item-footer"><span className="dvi-item-cost">Estimated cost: <strong>{currency.format(item.estimatedCost)}</strong></span></div>
            </div>
          </div>)}</div>
            : !loadError && <div className="dvi-empty">No inspection items added yet.</div>}
      </div>

      <form className="modal-form dvi-add-form" onSubmit={submit}>
        <div className="dvi-modal-subhead"><strong>Add damaged part or finding</strong></div>
        {submitError && <div className="form-error" role="alert">{submitError}</div>}
        <div className="form-row">
          <label className="field-label">Part name<input required maxLength={120} placeholder="Front brake pads" value={partName} onChange={(event) => setPartName(event.target.value)} /></label>
          <label className="field-label">Estimated cost (LKR)<input required type="number" min="0" step="0.01" placeholder="14500" value={estimatedCost} onChange={(event) => setEstimatedCost(event.target.value)} /></label>
        </div>
        <label className="field-label">Description / technician notes<textarea rows={3} maxLength={1000} placeholder="Describe the wear, damage, or recommended repair…" value={description} onChange={(event) => setDescription(event.target.value)} /></label>
        <ImagePicker label="Inspection photo" imageUrl={photoUrl} uploading={uploadingImage} error={imageError} onSelect={selectPhoto} onRemove={() => setPhotoUrl(null)} />
        <div className="modal-actions">
          <button type="button" className="button button-quiet" onClick={onClose}>Close</button>
          <button className="button button-dark" disabled={busy || uploadingImage}>{busy ? 'Adding…' : 'Add inspection item'}<Plus size={15} /></button>
        </div>
      </form>
    </section>
  </div>
}

function InvoiceCreateModal({ job, onClose, onSaved }: {
  job: Job
  onClose: () => void
  onSaved: (message: string) => Promise<void>
}) {
  const [amount, setAmount] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setBusy(true)
    setError('')
    try {
      await api('/invoices', {
        method: 'POST',
        body: JSON.stringify({ jobId: job.id, amount: Number(amount) }),
      })
      await onSaved('Invoice created and added to the customer portal.')
    } catch (reason) {
      setError((reason as ApiError).message || 'Could not create this invoice.')
    } finally {
      setBusy(false)
    }
  }

  return <div className="modal-backdrop" onMouseDown={(event) => { if (event.target === event.currentTarget) onClose() }}>
    <section className="modal-card" role="dialog" aria-modal="true" aria-labelledby="invoice-create-title">
      <div className="modal-heading"><div><div className="eyebrow"><span className="eyebrow-line" />CUSTOMER BILLING</div><h2 id="invoice-create-title">Create invoice</h2></div>
        <button className="icon-button" onClick={onClose} aria-label="Close"><X size={19} /></button></div>
      <form className="modal-form" onSubmit={submit}>
        {error && <div className="form-error" role="alert">{error}</div>}
        <div className="modal-hint"><strong>{job.vehicleLabel}</strong><br />{job.requestedService}<br />The invoice will be linked to this job and marked unpaid.</div>
        <label className="field-label">Amount (LKR)<input required type="number" min="0" step="0.01" value={amount} onChange={(event) => setAmount(event.target.value)} /></label>
        <div className="modal-actions">
          <button type="button" className="button button-quiet" onClick={onClose}>Cancel</button>
          <button className="button button-dark" disabled={busy}>{busy ? 'Creating…' : 'Create invoice'}<ArrowRight size={15} /></button>
        </div>
      </form>
    </section>
  </div>
}

function JobActionModal({ kind, job, onClose, onSaved }: {
  kind: 'assign' | 'diagnostic'
  job: Job
  onClose: () => void
  onSaved: (message: string) => Promise<void>
}) {
  const [mechanics, setMechanics] = useState<MechanicOption[]>([])
  const [mechanicId, setMechanicId] = useState(job.assignedMechanicId ?? '')
  const [note, setNote] = useState(job.diagnosticNote ?? '')
  const [loadingMechanics, setLoadingMechanics] = useState(kind === 'assign')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')

  useEffect(() => {
    if (kind !== 'assign') return
    let active = true
    void api<MechanicOption[]>('/users/mechanics')
      .then((result) => { if (active) setMechanics(result) })
      .catch((reason: unknown) => {
        if (active) setError((reason as ApiError).message || 'Could not load mechanics.')
      })
      .finally(() => { if (active) setLoadingMechanics(false) })
    return () => { active = false }
  }, [kind])

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setBusy(true)
    setError('')
    try {
      if (kind === 'assign') {
        await api(`/jobs/${job.id}/assign`, {
          method: 'PATCH',
          body: JSON.stringify({ mechanicId }),
        })
        await onSaved('Mechanic assigned to job.')
      } else {
        await api(`/jobs/${job.id}/diagnostics`, {
          method: 'PUT',
          body: JSON.stringify({ note }),
        })
        await onSaved('Diagnostic note saved.')
      }
    } catch (reason) {
      setError((reason as ApiError).message || 'Could not save this job update.')
    } finally {
      setBusy(false)
    }
  }

  const title = kind === 'assign' ? 'Assign mechanic' : 'Edit diagnostic note'
  return <div className="modal-backdrop" onMouseDown={(event) => { if (event.target === event.currentTarget) onClose() }}>
    <section className="modal-card" role="dialog" aria-modal="true" aria-labelledby="job-action-title">
      <div className="modal-heading"><div><div className="eyebrow"><span className="eyebrow-line" />JOB CARD</div><h2 id="job-action-title">{title}</h2></div>
        <button className="icon-button" onClick={onClose} aria-label="Close"><X size={19} /></button></div>
      <form className="modal-form" onSubmit={submit}>
        {error && <div className="form-error" role="alert">{error}</div>}
        {kind === 'assign'
          ? loadingMechanics ? <div className="loading-state">Loading mechanics…</div>
            : <label className="field-label">Mechanic
              <select required value={mechanicId} onChange={(event) => setMechanicId(event.target.value)}>
                <option value="">Select a mechanic</option>
                {job.assignedMechanicId && !mechanics.some((mechanic) => mechanic.id === job.assignedMechanicId)
                  && <option value={job.assignedMechanicId} disabled>{job.assignedMechanicName || 'Current mechanic'} (unavailable)</option>}
                {mechanics.map((mechanic) => <option key={mechanic.id} value={mechanic.id}>{mechanic.fullName}</option>)}
              </select>
            </label>
          : <label className="field-label">Diagnostic note
            <textarea rows={5} maxLength={2000} value={note} onChange={(event) => setNote(event.target.value)} />
            <small>{note.length}/2000 characters · Leave empty to clear the note.</small>
          </label>}
        <div className="modal-actions">
          <button type="button" className="button button-quiet" onClick={onClose}>Cancel</button>
          <button className="button button-dark" disabled={busy || loadingMechanics || (kind === 'assign' && !mechanics.length)}>
            {busy ? 'Saving…' : kind === 'assign' ? 'Assign mechanic' : 'Save note'}<ArrowRight size={15} />
          </button>
        </div>
      </form>
    </section>
  </div>
}

function PartEditModal({ part, onClose, onSaved }: {
  part: Part
  onClose: () => void
  onSaved: (message: string) => Promise<void>
}) {
  const [values, setValues] = useState({
    name: part.name,
    sku: part.sku,
    unitPrice: String(part.unitPrice),
    stockQuantity: String(part.stockQuantity),
  })
  const [imageUrl, setImageUrl] = useState<string | null>(part.imageUrl)
  const [uploadingImage, setUploadingImage] = useState(false)
  const [imageError, setImageError] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')

  async function selectImage(file: File) {
    setUploadingImage(true)
    setImageError('')
    try {
      setImageUrl(await uploadImage(file))
    } catch (reason) {
      setImageError(reason instanceof Error ? reason.message : 'Could not upload this image.')
    } finally {
      setUploadingImage(false)
    }
  }

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setBusy(true)
    setError('')
    try {
      await api(`/parts/${part.id}`, {
        method: 'PATCH',
        body: JSON.stringify({
          ...values,
          unitPrice: Number(values.unitPrice),
          stockQuantity: Number(values.stockQuantity),
          category: part.category,
          reorderLevel: part.reorderLevel,
          imageUrl,
        }),
      })
      await onSaved('Spare part updated.')
    } catch (reason) {
      setError((reason as ApiError).message || 'Could not update this spare part.')
    } finally {
      setBusy(false)
    }
  }

  return <div className="modal-backdrop" onMouseDown={(event) => { if (event.target === event.currentTarget) onClose() }}>
    <section className="modal-card" role="dialog" aria-modal="true" aria-labelledby="part-edit-title">
      <div className="modal-heading"><div><div className="eyebrow"><span className="eyebrow-line" />PARTS & SUPPLIES</div><h2 id="part-edit-title">Edit spare part</h2></div>
        <button className="icon-button" onClick={onClose} aria-label="Close"><X size={19} /></button></div>
      <form className="modal-form" onSubmit={submit}>
        {error && <div className="form-error" role="alert">{error}</div>}
        <label className="field-label">Part name<input required maxLength={120} value={values.name} onChange={(event) => setValues({ ...values, name: event.target.value })} /></label>
        <label className="field-label">SKU / code<input required maxLength={40} value={values.sku} onChange={(event) => setValues({ ...values, sku: event.target.value })} /></label>
        <label className="field-label">Unit price (LKR)<input required type="number" min="0" step="0.01" value={values.unitPrice} onChange={(event) => setValues({ ...values, unitPrice: event.target.value })} /></label>
        <label className="field-label">Stock quantity<input required type="number" min="0" step="1" value={values.stockQuantity} onChange={(event) => setValues({ ...values, stockQuantity: event.target.value })} /></label>
        <ImagePicker imageUrl={imageUrl} uploading={uploadingImage} error={imageError} onSelect={selectImage} onRemove={() => setImageUrl(null)} />
        <div className="modal-actions">
          <button type="button" className="button button-quiet" onClick={onClose}>Cancel</button>
          <button className="button button-dark" disabled={busy || uploadingImage}>{busy ? 'Saving…' : 'Save changes'}<ArrowRight size={15} /></button>
        </div>
      </form>
    </section>
  </div>
}

const auditActions = [
  'APPOINTMENT_REQUESTED',
  'CUSTOMER_ACCOUNT_CREATED',
  'JOB_ASSIGNED',
  'JOB_DIAGNOSTIC_NOTE_UPDATED',
  'JOB_STATUS_CHANGED',
  'MECHANIC_CREATED',
  'SPARE_PART_CREATED',
  'SPARE_PART_DEDUCTED',
  'SPARE_PART_UPDATED',
  'STAFF_ACCOUNT_CREATED',
  'USER_REGISTERED',
  'VEHICLE_CREATED',
]

function AuditLogs() {
  const [logs, setLogs] = useState<AuditLog[]>([])
  const [page, setPage] = useState(0)
  const [totalPages, setTotalPages] = useState(0)
  const [filters, setFilters] = useState({ action: '', actorId: '', from: '', to: '' })
  const [loading, setLoading] = useState(true)
  const [exporting, setExporting] = useState(false)
  const [error, setError] = useState('')
  const filterQuery = useMemo(() => {
    const params = new URLSearchParams()
    if (filters.action) params.set('action', filters.action)
    if (filters.actorId.trim()) params.set('actorId', filters.actorId.trim())
    if (filters.from) params.set('from', filters.from)
    if (filters.to) params.set('to', filters.to)
    return params.toString()
  }, [filters])

  useEffect(() => {
    let active = true
    const query = new URLSearchParams(filterQuery)
    query.set('page', String(page))
    query.set('size', '20')
    query.set('sort', 'createdAt,desc')
    void api<AuditPage>(`/audit-logs?${query.toString()}`)
      .then((result) => {
        if (!active) return
        setLogs(result.content)
        setTotalPages(result.totalPages)
      })
      .catch((reason: unknown) => {
        if (active) setError((reason as ApiError).message || 'Could not load audit logs.')
      })
      .finally(() => { if (active) setLoading(false) })
    return () => { active = false }
  }, [filterQuery, page])

  function updateFilter(key: keyof typeof filters, value: string) {
    setFilters((current) => ({ ...current, [key]: value }))
    setPage(0)
    setLoading(true)
    setError('')
  }

  function changePage(nextPage: number) {
    setPage(nextPage)
    setLoading(true)
    setError('')
  }

  async function exportCsv() {
    setExporting(true)
    setError('')
    try {
      const allLogs: AuditLog[] = []
      let exportPage = 0
      let totalPages = 1
      do {
        const query = new URLSearchParams(filterQuery)
        query.set('page', String(exportPage))
        query.set('size', '5000')
        query.set('sort', 'createdAt,desc')
        const result = await api<AuditPage>(`/audit-logs?${query.toString()}`)
        allLogs.push(...result.content)
        totalPages = result.totalPages
        exportPage += 1
      } while (exportPage < totalPages)

      const rows = [
        ['Timestamp', 'Actor', 'Action', 'Entity', 'EntityId', 'Details'],
        ...allLogs.map((log) => [
          log.timestamp,
          log.actorId,
          log.action,
          log.targetCollection,
          log.targetId,
          [log.beforeSummary, log.afterSummary].filter(Boolean).join(' | '),
        ]),
      ]
      const csv = rows.map((row) => row.map(csvCell).join(',')).join('\r\n')
      const url = URL.createObjectURL(new Blob([csv], { type: 'text/csv;charset=utf-8' }))
      const anchor = document.createElement('a')
      anchor.href = url
      anchor.download = `audit-logs-${new Date().toISOString().slice(0, 10)}.csv`
      document.body.appendChild(anchor)
      anchor.click()
      anchor.remove()
      URL.revokeObjectURL(url)
    } catch (reason) {
      setError((reason as ApiError).message || 'Could not export audit logs.')
    } finally {
      setExporting(false)
    }
  }

  return <section>
    <div className="page-heading"><div><div className="eyebrow"><span className="eyebrow-line" />ADMINISTRATION</div><h1>Audit logs<span className="heading-period">.</span></h1><p>Review recorded changes across the garage workspace.</p></div>
      <button className="button button-dark" onClick={() => void exportCsv()} disabled={exporting}><Download size={16} />{exporting ? 'Exporting…' : 'Export CSV'}</button>
    </div>
    <div className="panel full-job-panel">
      <div className="audit-filters">
        <label className="field-label">Action<select value={filters.action} onChange={(event) => updateFilter('action', event.target.value)}>
          <option value="">All actions</option>{auditActions.map((action) => <option value={action} key={action}>{action.replaceAll('_', ' ')}</option>)}
        </select></label>
        <label className="field-label">Actor ID<input value={filters.actorId} onChange={(event) => updateFilter('actorId', event.target.value)} placeholder="Exact actor ID" /></label>
        <label className="field-label">From<input type="date" value={filters.from} onChange={(event) => updateFilter('from', event.target.value)} /></label>
        <label className="field-label">To<input type="date" value={filters.to} onChange={(event) => updateFilter('to', event.target.value)} /></label>
      </div>
      {error && <div className="alert alert-error" role="alert"><ShieldCheck size={17} /><span>{error}</span></div>}
      {loading ? <div className="loading-state">Loading audit logs…</div> : logs.length ? <div className="table-scroll">
        <table className="data-table audit-table"><thead><tr><th>TIMESTAMP</th><th>ACTOR</th><th>ACTION</th><th>ENTITY</th><th>ENTITY ID</th><th>DETAILS</th></tr></thead>
          <tbody>{logs.map((log) => {
            const details = [log.beforeSummary, log.afterSummary].filter(Boolean).join(' | ')
            return <tr key={log.id}>
              <td>{auditTimestamp.format(new Date(log.timestamp))}</td><td>{log.actorId}</td><td>{log.action}</td>
              <td>{log.targetCollection}</td><td>{log.targetId}</td>
              <td><details><summary>{details.length > 50 ? `${details.slice(0, 50)}…` : details || '—'}</summary>
                {details.length > 50 && <span>{details}</span>}</details></td>
            </tr>
          })}</tbody>
        </table>
      </div> : <div className="empty-table"><div className="empty-icon"><FileText size={20} /></div><div><strong>No audit events found</strong><span>Try changing or clearing the filters.</span></div></div>}
      <div className="audit-pagination">
        <button className="button button-quiet" onClick={() => changePage(Math.max(0, page - 1))} disabled={loading || page === 0}><ChevronLeft size={15} /> Previous</button>
        <span>Page {totalPages ? page + 1 : 0} of {totalPages}</span>
        <button className="button button-quiet" onClick={() => changePage(Math.min(totalPages - 1, page + 1))} disabled={loading || page >= totalPages - 1}><span>Next</span><ChevronRight size={15} /></button>
      </div>
    </div>
  </section>
}

function csvCell(value: string | null | undefined) {
  return `"${(value ?? '').replaceAll('"', '""')}"`
}

function DataModal({ kind, vehicles, jobs, parts, selectedCustomerId, onClose, onError, onSaved }: {
  kind: 'vehicle' | 'appointment' | 'part' | 'partUsage' | 'customerVehicle'
  vehicles: Vehicle[]
  jobs: Job[]
  parts: Part[]
  selectedCustomerId: string | null
  onClose: () => void
  onError: (reason: unknown) => void
  onSaved: (message: string) => Promise<void>
}) {
  const [busy, setBusy] = useState(false)
  const [values, setValues] = useState<Record<string, string>>({})
  const [imageUrl, setImageUrl] = useState<string | null>(null)
  const [uploadingImage, setUploadingImage] = useState(false)
  const [imageError, setImageError] = useState('')
  const activeJobs = jobs.filter((job) => !['COMPLETED', 'DELIVERED'].includes(job.status))
  const selectedPart = parts.find((part) => part.id === values.partId)
  const title = kind === 'vehicle' ? 'Register a vehicle'
    : kind === 'appointment' ? 'Request a service'
      : kind === 'partUsage' ? 'Use a spare part'
        : kind === 'customerVehicle' ? 'Add customer vehicle'
        : 'Add spare part'

  async function selectPartImage(file: File) {
    setUploadingImage(true)
    setImageError('')
    try {
      setImageUrl(await uploadImage(file))
    } catch (reason) {
      setImageError(reason instanceof Error ? reason.message : 'Could not upload this image.')
    } finally {
      setUploadingImage(false)
    }
  }

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setBusy(true)
    try {
      if (kind === 'vehicle' || kind === 'customerVehicle') {
        if (kind === 'customerVehicle' && !selectedCustomerId) {
          throw new Error('Select a customer before registering a vehicle.')
        }
        const path = kind === 'vehicle' ? '/vehicles' : `/vehicles/customer/${selectedCustomerId}`
        await api(path, { method: 'POST', body: JSON.stringify({ ...values, year: Number(values.year), mileage: Number(values.mileage || 0) }) })
        await onSaved(kind === 'vehicle' ? 'Vehicle registered successfully.' : 'Vehicle added to customer account.')
      } else if (kind === 'appointment') {
        await api('/jobs', { method: 'POST', body: JSON.stringify({ ...values, appointmentAt: new Date(values.appointmentAt).toISOString() }) })
        await onSaved('Your service request is on its way.')
      } else if (kind === 'part') {
        await api('/parts', { method: 'POST', body: JSON.stringify({ ...values, unitPrice: Number(values.unitPrice), stockQuantity: Number(values.stockQuantity), reorderLevel: Number(values.reorderLevel), imageUrl }) })
        await onSaved('Spare part added to inventory.')
      } else {
        await api(`/jobs/${values.jobId}/parts`, {
          method: 'POST',
          body: JSON.stringify({ partId: values.partId, quantity: Number(values.quantity) }),
        })
        await onSaved('Part issued to the job card and inventory updated.')
      }
    } catch (reason) {
      onError(reason)
    } finally {
      setBusy(false)
    }
  }

  return <div className="modal-backdrop" onMouseDown={(event) => { if (event.target === event.currentTarget) onClose() }}><section className="modal-card" role="dialog" aria-modal="true" aria-labelledby="modal-title">
    <div className="modal-heading"><div><div className="eyebrow"><span className="eyebrow-line" />GARAGE WORKSPACE</div><h2 id="modal-title">{title}</h2></div><button className="icon-button" onClick={onClose} aria-label="Close"><X size={19} /></button></div>
    <form className="modal-form" onSubmit={submit}>
      {(kind === 'vehicle' || kind === 'customerVehicle') && <>
        <div className="form-row"><Field label="Make" placeholder="Toyota" required onChange={(value) => setValues({ ...values, make: value })} /><Field label="Model" placeholder="Corolla" required onChange={(value) => setValues({ ...values, model: value })} /></div>
        <div className="form-row"><Field label="License plate" placeholder="ABC 1234" required onChange={(value) => setValues({ ...values, licensePlate: value })} /><Field label="Year" type="number" placeholder="2022" required min="1950" max="2100" onChange={(value) => setValues({ ...values, year: value })} /></div>
        <div className="form-row"><Field label="Current mileage (km)" type="number" placeholder="24000" min="0" onChange={(value) => setValues({ ...values, mileage: value })} /><Field label="VIN" placeholder="Vehicle identification number" onChange={(value) => setValues({ ...values, vin: value })} /></div>
      </>}
      {kind === 'appointment' && <>
        <label className="field-label">Vehicle<select required value={values.vehicleId ?? ''} onChange={(event) => setValues({ ...values, vehicleId: event.target.value })}><option value="">Select a vehicle</option>{vehicles.map((vehicle) => <option value={vehicle.id} key={vehicle.id}>{vehicle.make} {vehicle.model} · {vehicle.licensePlate}</option>)}</select></label>
        <label className="field-label">What does your vehicle need?<textarea required maxLength={500} rows={3} placeholder="Describe the service or concern…" value={values.requestedService ?? ''} onChange={(event) => setValues({ ...values, requestedService: event.target.value })} /></label>
        <Field label="Preferred appointment" type="datetime-local" required min={earliestAppointment} onChange={(value) => setValues({ ...values, appointmentAt: value })} />
        {!vehicles.length && <div className="modal-hint">Register a vehicle first to request a service appointment.</div>}
      </>}
      {kind === 'part' && <>
        <div className="form-row"><Field label="SKU" placeholder="OIL-5W30-01" required onChange={(value) => setValues({ ...values, sku: value })} /><Field label="Part name" placeholder="Engine oil 5W-30" required onChange={(value) => setValues({ ...values, name: value })} /></div>
        <div className="form-row"><Field label="Category" placeholder="Lubricants" required onChange={(value) => setValues({ ...values, category: value })} /><Field label="Unit price (LKR)" type="number" placeholder="4500" min="0" step="0.01" required onChange={(value) => setValues({ ...values, unitPrice: value })} /></div>
        <div className="form-row"><Field label="Opening stock" type="number" placeholder="24" min="0" required onChange={(value) => setValues({ ...values, stockQuantity: value })} /><Field label="Reorder level" type="number" placeholder="5" min="0" required onChange={(value) => setValues({ ...values, reorderLevel: value })} /></div>
        <ImagePicker imageUrl={imageUrl} uploading={uploadingImage} error={imageError} onSelect={selectPartImage} onRemove={() => setImageUrl(null)} />
      </>}
      {kind === 'partUsage' && <>
        <label className="field-label">Active job card<select required value={values.jobId ?? ''} onChange={(event) => setValues({ ...values, jobId: event.target.value })}><option value="">Select a job card</option>{activeJobs.map((job) => <option value={job.id} key={job.id}>{job.vehicleLabel} · {job.requestedService}</option>)}</select></label>
        <label className="field-label">Spare part<select required value={values.partId ?? ''} onChange={(event) => setValues({ ...values, partId: event.target.value })}><option value="">Select a part</option>{parts.map((part) => <option value={part.id} key={part.id} disabled={part.stockQuantity === 0}>{part.name} · {part.stockQuantity} available</option>)}</select></label>
        <Field label="Quantity" type="number" placeholder="1" min="1" max={selectedPart?.stockQuantity?.toString()} required onChange={(value) => setValues({ ...values, quantity: value })} />
        {(!activeJobs.length || !parts.length) && <div className="modal-hint">An active job card and catalog parts are required before issuing stock.</div>}
      </>}
      {(kind === 'appointment' && !vehicles.length) || (kind === 'partUsage' && (!activeJobs.length || !parts.length))
        ? <button className="button button-dark modal-submit" type="button" onClick={onClose}>Close</button>
        : <div className="modal-actions"><button type="button" className="button button-quiet" onClick={onClose}>Cancel</button><button className="button button-dark" disabled={busy || (kind === 'part' && uploadingImage)}>{busy ? 'Saving…' : kind === 'appointment' ? 'Send service request' : kind === 'vehicle' || kind === 'customerVehicle' ? 'Save vehicle' : kind === 'part' ? 'Add to inventory' : 'Issue part to job'}<ArrowRight size={15} /></button></div>}
    </form>
  </section></div>
}

function Field({ label, type = 'text', placeholder, required, min, max, step, onChange }: { label: string; type?: string; placeholder?: string; required?: boolean; min?: string; max?: string; step?: string; onChange: (value: string) => void }) {
  return <label className="field-label">{label}<input type={type} placeholder={placeholder} required={required} min={min} max={max} step={step} onChange={(event) => onChange(event.target.value)} /></label>
}

function greeting() {
  const hour = new Date().getHours()
  if (hour < 12) return 'Good morning'
  if (hour < 17) return 'Good afternoon'
  return 'Good evening'
}

export default App
