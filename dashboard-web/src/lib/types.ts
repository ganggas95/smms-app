export interface Admin {
  id: string;
  username: string;
  isActive: boolean;
  lastLoginAt?: number | null;
}

export interface AuthResponse {
  admin: Admin;
  csrfToken: string;
  expiresAt: number;
}

export interface SessionResponse {
  admin: Admin;
  csrfToken: string;
}

export interface SetupStatus {
  initialized: boolean;
}

export interface Mosque {
  id: string;
  name: string;
  address: string | null;
  village: string | null;
  district: string | null;
  regency: string | null;
  province: string | null;
  latitude: number | null;
  longitude: number | null;
  timezone: string;
  logoPath: string | null;
  contact: string | null;
  hijriOffsetDays: number;
  createdAt: number;
  updatedAt: number;
}

export interface Prayer {
  id: string;
  date: string;
  prayer: string;
  time: string;
  source: string;
  isApproved: boolean;
  updatedAt: number;
}

export interface PrayerList {
  items: Prayer[];
}

export interface IqamahRule {
  prayer: string;
  intervalMinutes: number;
}

export interface IqamahRules {
  rules: IqamahRule[];
}

export interface IqamahOverride {
  id: string;
  date: string;
  prayer: string;
  intervalMinutes: number;
  note: string | null;
}

export interface Officer {
  id: string;
  name: string;
  category: string;
  phone: string | null;
  notes: string | null;
  isActive: boolean;
}

export interface Assignment {
  id: string;
  date: string;
  prayer: string;
  imamId: string | null;
  muazinId: string | null;
  notes: string | null;
}

export interface FridayAssignment {
  role: string;
  officerId: string;
}

export interface FridayService {
  id: string;
  date: string;
  khutbahTopic: string | null;
  notes: string | null;
  assignments: FridayAssignment[];
}

export interface FridayList {
  items: FridayService[];
}

export interface Announcement {
  id: string;
  title: string;
  content: string;
  priority: number;
  startAt: number;
  endAt: number | null;
  isActive: boolean;
  archivedAt: number | null;
  createdAt: number;
  updatedAt: number;
}

export interface DisplayConfig {
  slide: string;
  durationSeconds: number;
  enabled: boolean;
  order: number;
}

export interface SyncLocation {
  province: string;
  kabkota: string;
  timezone: string;
}

export interface SyncStatus {
  provider: string;
  enabled: boolean;
  location: SyncLocation | null;
  mosqueTimezone: string | null;
  timezoneMatches: boolean;
  autoSync: boolean;
  autoApproveNew: boolean;
  lastAttemptAt: number | null;
  lastSuccessAt: number | null;
  status: string;
  error: string | null;
  pendingCount: number;
  attribution: string;
}

export interface SyncConfig {
  provider: string;
  province: string | null;
  kabkota: string | null;
  timezone: string | null;
  autoSync: boolean;
  autoApproveNew: boolean;
  termsAcceptedAt: number | null;
  termsVersion: string | null;
}

export interface SyncCandidate {
  id: string;
  date: string;
  prayer: string;
  oldTime: string | null;
  newTime: string;
  oldSource: string | null;
  kind: string;
}

export interface SyncPreview {
  items: SyncCandidate[];
}

export interface SyncFetchResult {
  months: string[];
  newCount: number;
  updateCount: number;
  conflictCount: number;
  pendingCount: number;
  usedCacheCount: number;
}

export interface SyncApplyResult {
  applied: number;
  pending: number;
}

export interface SystemStatus {
  version: string;
  uptimeSeconds: number;
  serverPort: number;
  databaseHealthy: boolean;
  setupCompleted: boolean;
  lastBackupAt: number | null;
  lastSyncAt: number | null;
  clockWarning: boolean;
  timeTrust?: string | null;
  timeSource?: string | null;
  lastTimeSyncAt?: number | null;
  timeSyncError?: string | null;
  deviceNow?: number | null;
  homeLauncher: boolean;
}

export interface TimeSyncResult {
  trust: string;
  source: string | null;
  deviceNow: number;
  lastSyncAt: number | null;
  error: string | null;
}

export interface NetworkInfo {
  url: string | null;
  ip: string | null;
  port: number;
  connected: boolean;
}

export interface AuditEntry {
  id: string;
  adminId: string | null;
  action: string;
  entityType: string;
  entityId: string | null;
  changeSummary: string | null;
  ip: string | null;
  createdAt: number;
}

export interface AuditPage {
  items: AuditEntry[];
  total: number;
  limit: number;
  offset: number;
}

export interface VersionInfo {
  version: string;
  buildType: string | null;
}

export interface DisplayBackground {
  mode: string;
  color: string;
  dimPercent: number;
  imageVersion: number | null;
  imageUrl: string | null;
}

export interface FocusBackground {
  opacityPercent: number;
  panelOpacityPercent: number;
  imageVersion: number | null;
  imageUrl: string | null;
}

export interface DisplayTheme {
  themeId: string;
}

export interface CountdownCopy {
  title: string;
  body: string;
  source: string;
  silentIcons: boolean;
}

export interface CountdownWording {
  preAzan: CountdownCopy;
  azan: CountdownCopy;
  preIqamah: CountdownCopy;
  iqamah: CountdownCopy;
  recovery: CountdownCopy;
  fridayKhutbah: CountdownCopy;
  fridayShalat: CountdownCopy;
}

export interface AudioPreviewState {
  state: "IDLE" | "PLAYING";
  assetId: string | null;
  title: string | null;
  startedAt: number | null;
  message: string | null;
}

export interface LowPowerConfig {
  enabled: boolean;
  startTime: string;
  durationMinutes: number;
  dimPercent: number;
}

export interface BackupInfo {
  name: string;
  sizeBytes: number;
  createdAt: number;
  encrypted: boolean;
  schemaVersion?: number | null;
}

export interface BackupList {
  items: BackupInfo[];
}

export interface RestoreResult {
  tablesRestored: number;
  safetyBackup: string | null;
  filesRestored: number;
}

export interface CsvPreviewRow {
  line: number;
  date: string;
  prayer: string;
  time: string;
}

export interface CsvImportIssue {
  line: number;
  message: string;
}

export interface CsvImportResult {
  ok: boolean;
  dryRun: boolean;
  imported: number;
  preview: CsvPreviewRow[];
  issues: CsvImportIssue[];
}

export interface Inspiration {
  id: string;
  category: string;
  arabicText: string | null;
  text: string;
  source: string | null;
  sortOrder: number;
  isActive: boolean;
  createdAt: number;
  updatedAt: number;
  fridayOnly: boolean;
  ramadhanOnly: boolean;
}

export interface InspirationList {
  items: Inspiration[];
}

export interface MediaAsset {
  id: string;
  kind: string;
  category: string | null;
  title: string;
  sourceType: string;
  url: string | null;
  mimeType: string | null;
  sizeBytes: number;
  durationMs: number | null;
  createdAt: number;
}

export interface MediaAssetList {
  items: MediaAsset[];
}

export interface AudioEvent {
  prayer: string;
  assetId: string | null;
  leadMinutes: number;
  loop: boolean;
  enabled: boolean;
  assetIds?: string[];
}

export interface AudioEvents {
  events: AudioEvent[];
}

export interface AudioPriorityEvent extends AudioEvent {}

export interface AudioPriorityEvents {
  events: AudioPriorityEvent[];
}

export interface AudioMarker {
  slot: string;
  assetId: string | null;
  enabled: boolean;
}

export interface AudioMarkers {
  markers: AudioMarker[];
}

export interface AuxiliaryTime {
  id: string;
  date: string;
  timeName: string;
  time: string;
  source: string;
  updatedAt: number;
}

export interface AuxiliaryTimeList {
  items: AuxiliaryTime[];
}

export interface AuxiliaryVisibility {
  enabled: string[];
}

export interface FridayConfig {
  enabled: boolean;
  audioEnabled: boolean;
  audioAssetId: string | null;
  audioLeadMinutes: number;
  audioLoop: boolean;
  mainAudioEnabled: boolean;
  mainAudioAssetId: string | null;
  mainAudioLeadMinutes: number;
  mainAudioLoop: boolean;
  preAzanSeconds: number;
  azanMinutes: number;
  khutbahMinutes: number;
  shalatMinutes: number;
  audioAssetIds?: string[];
  mainAudioAssetIds?: string[];
}

export interface MediaSlide {
  id: string;
  title: string;
  sourceType: string;
  url: string | null;
  assetId: string | null;
  presentation: string;
  durationSeconds: number;
  activeFrom: number | null;
  activeUntil: number | null;
  priority: number;
  enabled: boolean;
  createdAt: number;
  updatedAt: number;
}

export interface MediaSlideList {
  items: MediaSlide[];
}

export interface RamadhanConfig {
  enabled: boolean;
  firstNightDate: string | null;
  nights: number;
  imsakOffsetMinutes: number;
  imsak20AssetId: string | null;
  imsak10AssetId: string | null;
  imsak5AssetId: string | null;
  imsakNowAssetId: string | null;
  updatedAt: number;
}

export interface RamadhanOfficer {
  id: string;
  date: string;
  role: string;
  officerId: string;
}

export interface RamadhanOfficerList {
  items: RamadhanOfficer[];
}

export interface PengajianEvent {
  id: string;
  title: string;
  date: string;
  startTime: string;
  endTime: string;
  focusMode: boolean;
  isEnabled: boolean;
  hasImage: boolean;
  imageVersion: number | null;
  imageUrl: string | null;
  createdAt: number;
  updatedAt: number;
}

export interface PengajianList {
  items: PengajianEvent[];
}

export interface DisplayResolution {
  width: number;
  height: number;
  detected: boolean;
  detectedAt: number | null;
  message: string;
}

export interface PowerStatus {
  enabled: boolean;
  configured: boolean;
  online: boolean;
  relayOn?: boolean | null;
  deviceUrl?: string | null;
  deviceName?: string | null;
  firmware?: string | null;
  ip?: string | null;
  rssiDbm?: number | null;
  uptimeSeconds?: number | null;
  resetReason?: string | null;
  resetReasonCode?: number | null;
  bootCount?: number | null;
  brownoutCount?: number | null;
  temperatureC?: number | null;
  temperatureValid?: boolean | null;
  temperatureSensorReady?: boolean | null;
  temperatureSensorCount?: number | null;
  temperatureSensor?: string | null;
  temperatureAgeSeconds?: number | null;
  temperatureStatus?: string | null;
  temperatureWarnC?: number | null;
  temperatureCriticalC?: number | null;
  lastSeenAt?: number | null;
  lastError?: string | null;
}

export interface PowerConfig {
  enabled: boolean;
  deviceUrl: string;
  hasToken: boolean;
}

export interface PowerAutomationConfig {
  autoOnEnabled: boolean;
  autoOnLeadSeconds: number;
  autoOffEnabled: boolean;
}
