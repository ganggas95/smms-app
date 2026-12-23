import { useEffect, useState } from "react";
import { ApiError, apiGet, apiPost, clearCsrfToken, errorMessage, setCsrfToken } from "./lib/api";
import { navigate, usePathname } from "./lib/router";
import type { Admin, AuthResponse, SessionResponse, SetupStatus } from "./lib/types";
import { Layout } from "./components/Layout";
import { Button } from "./components/ui";
import { SetupPage } from "./pages/SetupPage";
import { LoginPage } from "./pages/LoginPage";
import { OverviewPage } from "./pages/OverviewPage";
import { MosquePage } from "./pages/MosquePage";
import { PrayersPage } from "./pages/PrayersPage";
import { IqamahPage } from "./pages/IqamahPage";
import { OfficersPage } from "./pages/OfficersPage";
import { AssignmentsPage } from "./pages/AssignmentsPage";
import { FridayPage } from "./pages/FridayPage";
import { RamadhanPage } from "./pages/RamadhanPage";
import { PengajianPage } from "./pages/PengajianPage";
import { AnnouncementsPage } from "./pages/AnnouncementsPage";
import { DisplayPage } from "./pages/DisplayPage";
import { InspirationsPage } from "./pages/InspirationsPage";
import { AudioPage } from "./pages/AudioPage";
import { MediaPage } from "./pages/MediaPage";
import { SyncPage } from "./pages/SyncPage";
import { SystemPage } from "./pages/SystemPage";
import { PowerPage } from "./pages/PowerPage";
import { BackupPage } from "./pages/BackupPage";
import { AccountPage } from "./pages/AccountPage";

type Phase = "loading" | "setup" | "login" | "ready" | "offline";

interface ActiveSession {
  admin: Admin;
  csrfToken: string;
}

export function App() {
  const path = usePathname();
  const [phase, setPhase] = useState<Phase>("loading");
  const [session, setSession] = useState<ActiveSession | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    let active = true;
    setPhase("loading");
    setError(null);

    async function bootstrap() {
      try {
        const setup = await apiGet<SetupStatus>("/setup/status");
        if (!active) return;
        if (!setup.initialized) {
          setPhase("setup");
          return;
        }
        try {
          const current = await apiGet<SessionResponse>("/auth/session");
          if (!active) return;
          setCsrfToken(current.csrfToken);
          setSession({ admin: current.admin, csrfToken: current.csrfToken });
          setPhase("ready");
        } catch (cause) {
          if (!active) return;
          if (cause instanceof ApiError && cause.status === 401) {
            setPhase("login");
            return;
          }
          throw cause;
        }
      } catch (cause) {
        if (!active) return;
        setError(errorMessage(cause));
        setPhase("offline");
      }
    }

    void bootstrap();
    return () => {
      active = false;
    };
  }, [attempt]);

  useEffect(() => {
    const unauthorized = () => {
      clearCsrfToken();
      setSession(null);
      setPhase("login");
      navigate("/login", { replace: true });
    };
    window.addEventListener("smms:unauthorized", unauthorized);
    return () => window.removeEventListener("smms:unauthorized", unauthorized);
  }, []);

  useEffect(() => {
    if (phase === "ready" && (path === "/login" || path === "/setup")) {
      navigate("/", { replace: true });
    }
    window.scrollTo({ top: 0, behavior: "smooth" });
  }, [path, phase]);

  function authenticated(result: AuthResponse) {
    setCsrfToken(result.csrfToken);
    setSession({ admin: result.admin, csrfToken: result.csrfToken });
    setPhase("ready");
    setError(null);
    navigate("/", { replace: true });
  }

  async function logout() {
    try {
      await apiPost<void>("/auth/logout");
    } catch {
      // The local session is cleared even if the server session already expired.
    } finally {
      clearCsrfToken();
      setSession(null);
      setPhase("login");
      navigate("/login", { replace: true });
    }
  }

  if (phase === "loading") {
    return (
      <div className="boot-screen">
        <span className="brand-mark">SMMS</span>
        <span className="spinner" />
        <p>Menghubungkan ke server lokal...</p>
      </div>
    );
  }

  if (phase === "offline") {
    return (
      <div className="boot-screen">
        <span className="brand-mark">SMMS</span>
        <h1>Server belum dapat dihubungi</h1>
        <p>{error ?? "Pastikan TV menyala dan perangkat berada di jaringan yang sama."}</p>
        <Button onClick={() => setAttempt((value) => value + 1)}>Coba lagi</Button>
      </div>
    );
  }

  if (phase === "setup") return <SetupPage onAuthenticated={authenticated} />;
  if (phase === "login" || !session) return <LoginPage onAuthenticated={authenticated} />;

  return (
    <Layout admin={session.admin} path={path} onLogout={() => void logout()}>
      {renderPage(path, session.admin, () => void logout())}
    </Layout>
  );
}

function renderPage(path: string, admin: Admin, logout: () => void) {
  switch (path) {
    case "/":
      return <OverviewPage />;
    case "/mosque":
      return <MosquePage />;
    case "/prayers":
      return <PrayersPage />;
    case "/iqamah":
      return <IqamahPage />;
    case "/officers":
      return <OfficersPage />;
    case "/assignments":
      return <AssignmentsPage />;
    case "/friday":
      return <FridayPage />;
    case "/ramadhan":
      return <RamadhanPage />;
    case "/pengajian":
      return <PengajianPage />;
    case "/announcements":
      return <AnnouncementsPage />;
    case "/display":
      return <DisplayPage />;
    case "/inspirations":
      return <InspirationsPage />;
    case "/audio":
      return <AudioPage />;
    case "/media":
      return <MediaPage />;
    case "/sync":
      return <SyncPage />;
    case "/power":
      return <PowerPage />;
    case "/system":
      return <SystemPage />;
    case "/backup":
      return <BackupPage />;
    case "/account":
      return <AccountPage admin={admin} onLogout={logout} />;
    default:
      return (
        <div className="state-box">
          <strong>Halaman tidak ditemukan</strong>
          <p>Alamat {path} tidak dikenali.</p>
          <Button onClick={() => navigate("/")}>Kembali ke ringkasan</Button>
        </div>
      );
  }
}
