import React, { useCallback, useEffect, useRef, useState } from "react";
import RestaurantList from "../restaurant_library/restaurant_library.jsx";
import CourierDashboard from "../courier_dashboard/courier_dashboard_page.jsx";
import OperatorDashboard from "../operator_dashboard/operator_dashboard_page.jsx";
import MapPage from "../map_page/map_page.jsx";
import OrderHistory from "../order_history.jsx";
import { api } from "../../../api";
import { useCommandLog } from "../output_console/command_log";
import { CommandLogProvider } from "../output_console/command_log_provider";
import OutputConsole from "../output_console/output_console";
import ResetControl from "../reset_control";
import Icon from "../icons";
import { roleLabel } from "../status_text";

const TAGLINES = {
  CUSTOMER: "What are you craving tonight?",
  RESTAURANT_STAFF: "Manage your menu and keep orders moving.",
  COURIER: "Go on duty, pick up and deliver.",
  PLATFORM_OPERATOR: "Everything running on the platform tonight."
};

const DEMO_ACCOUNTS = [
  ["customer", "Customer", "Order food", "bag"],
  ["restaurant", "Restaurant", "Run the kitchen", "store"],
  ["courier", "Courier", "Deliver orders", "bike"],
  ["operator", "Operator", "Oversee it all", "map"]
];

// Keep the current tab in the address so refresh, back and shared links work.
const VIEW_PATHS = { restaurants: "#/home", map: "#/map", history: "#/orders" };
const viewFromAddress = () => Object.keys(VIEW_PATHS).find((id) => VIEW_PATHS[id] === window.location.hash) ?? "restaurants";

function greeting() {
  const hour = new Date().getHours();
  if (hour >= 5 && hour < 12) return "Good morning.";
  return hour >= 12 && hour < 18 ? "Good afternoon." : "Good evening.";
}

function Footer() {
  return <footer><p>&copy; 2026 Midnight Munchies. All rights reserved.</p></footer>;
}

function readFile(file) {
  if (!file) return Promise.resolve(null);
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(reader.result);
    reader.onerror = () => reject(new Error("Unable to read the selected file."));
    reader.readAsDataURL(file);
  });
}

function RegistrationScreen() {
  const { record, changeIdentity } = useCommandLog();
  const submitting = useRef(false);
  const authVersion = useRef(0);
  const dashboardEpoch = useRef(0);
  const [isLogin, setIsLogin] = useState(true);
  const [user, setUser] = useState(null);
  const [error, setError] = useState("");
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [view, setCurrentView] = useState(viewFromAddress);
  const setView = useCallback((next) => {
    setCurrentView(next);
    if (viewFromAddress() !== next) window.location.hash = VIEW_PATHS[next];
  }, []);
  useEffect(() => {
    const followAddress = () => setCurrentView(viewFromAddress());
    window.addEventListener("hashchange", followAddress);
    return () => window.removeEventListener("hashchange", followAddress);
  }, []);
  const [openRequest, setOpenRequest] = useState(null);
  const [isResetting, setIsResetting] = useState(false);
  const [dashboardVersion, setDashboardVersion] = useState(0);
  const [resetNotice, setResetNotice] = useState("");
  const [formData, setFormData] = useState({
    role: "",
    username: "",
    password: "",
    // Role-specific fields
    restaurant_name: "",
    menu: null, 
    logo: null
  });

  useEffect(() => {
    let active = true;
    const version = authVersion.current;
    api.currentUser().then((account) => {
      if (active && version === authVersion.current) { changeIdentity(`${account.id}:${account.role}`); setUser(account); }
    })
      .catch((sessionError) => {
        if (active && version === authVersion.current && sessionError.status !== 401) {
          setError(sessionError.message);
          changeIdentity(null, { action: 'Restore session', outcome: 'error', message: sessionError.message, httpStatus: sessionError.status });
        }
      });
    return () => { active = false; };
  }, [changeIdentity]);

  // Handle standard text/select inputs
  const handleChange = (e) => {
    const { name, value } = e.target;
    setFormData((prev) => ({
      ...prev,
      [name]: value,
    }));
  };

  // Handle file inputs separately
  const handleFileChange = (e) => {
    const { name, files } = e.target;
    setFormData((prev) => ({
      ...prev,
      [name]: files[0],
    }));
  };

  const handleSubmit = async (e, demoAccount = null) => {
    e.preventDefault();
    if (submitting.current) return;
    setError("");
    const loggingIn = isLogin || Boolean(demoAccount);
    const action = loggingIn ? 'Log in' : 'Register';
    const validationError = (message) => {
      setError(message);
      record({ action, outcome: 'error', message });
    };
    if (!loggingIn) {
      if (!formData.role) {
        validationError("Please select a role.");
        return;
      }
      if (formData.role === "restaurant" && !formData.restaurant_name.trim()) {
        validationError("Please provide the restaurant name.");
        return;
      }
    }
    submitting.current = true;
    authVersion.current += 1;
    setIsSubmitting(true);
    try {
      let account;
      if (demoAccount) {
        account = await api.login(`${demoAccount}@example.com`, "password");
      } else if (isLogin) {
        account = await api.login(formData.username, formData.password);
      } else {
        const role = formData.role === "restaurant" ? "RESTAURANT_STAFF" : formData.role.toUpperCase();
        const details = formData.role === "restaurant" ? {
          restaurantName: formData.restaurant_name.trim(),
          restaurantLogo: await readFile(formData.logo),
          menu: await readFile(formData.menu),
        } : {};
        account = await api.register(formData.username, formData.password, role, details);
      }
      changeIdentity(`${account.id}:${account.role}`, { action, outcome: 'success', message: loggingIn ? 'Logged in successfully.' : 'Account registered successfully.' });
      setUser(account);
    } catch (err) {
      const message = err.status === 401 ? "Invalid username or password." : err.message;
      setError(message);
      record({ action, outcome: 'error', message, httpStatus: err.status });
    } finally {
      submitting.current = false;
      setIsSubmitting(false);
    }
  };

  const handleLogout = async () => {
    if (submitting.current) return;
    submitting.current = true;
    authVersion.current += 1;
    setIsSubmitting(true);
    try {
      await api.logout();
    } catch (logoutError) {
      setError(logoutError.message);
      record({ action: 'Log out', outcome: 'error', message: logoutError.message, httpStatus: logoutError.status });
      return;
    } finally {
      submitting.current = false;
      setIsSubmitting(false);
    }
    changeIdentity(null, { action: 'Log out', outcome: 'success', message: 'Logged out successfully.' });
    setUser(null);
    setView("restaurants");
    setOpenRequest(null);
    setResetNotice("");
    setError("");
    setFormData({
      role: "",
      username: "",
      password: "",
      restaurant_name: "",
      menu: null,
      logo: null,
    });
  };

  const handleSessionExpired = useCallback((message, entries) => {
    authVersion.current += 1;
    changeIdentity(null, entries ?? { action: 'Session expired', outcome: 'error', message: 'Your session expired. Please log in again.', httpStatus: 401 });
    setUser(null);
    setView("restaurants");
    setOpenRequest(null);
    setResetNotice("");
    setIsLogin(true);
    setError(message);
    setFormData((previous) => ({ ...previous, password: "" }));
  }, [changeIdentity, setView]);

  const handleViewSessionExpired = useCallback((message) => {
    if (dashboardEpoch.current === dashboardVersion) handleSessionExpired(message);
  }, [dashboardVersion, handleSessionExpired]);

  const handleReset = async () => {
    if (user?.role !== 'PLATFORM_OPERATOR' || submitting.current) return;
    submitting.current = true;
    authVersion.current += 1;
    setIsResetting(true);
    // Remount the active view even when a fast response batches the pending render.
    setDashboardVersion(++dashboardEpoch.current);
    setOpenRequest(null);
    setError("");
    setResetNotice("");
    try {
      let result;
      try {
        result = await api.resetSimulator();
      } catch (resetError) {
        const entry = { action: 'Reset simulator', outcome: 'error', message: resetError.message, httpStatus: resetError.status };
        if (resetError.status === 401) handleSessionExpired(resetError.message, entry);
        else { setError(resetError.message); record(entry); }
        return;
      }

      const restored = { action: 'Reset simulator', outcome: 'success', status: result.status, message: result.message };
      // Reset removes runtime accounts and their sessions, including a runtime operator.
      // Keep reset success distinct from a subsequent session/refresh failure.
      try {
        const account = await api.currentUser();
        changeIdentity(`${account.id}:${account.role}`, restored);
        setUser(account);
        setResetNotice(result.message);
      } catch (sessionError) {
        const message = sessionError.status === 401
          ? 'Reset succeeded. Your session ended. Please log in again.'
          : `Reset succeeded, but your session could not be checked: ${sessionError.message}. Please log in again.`;
        handleSessionExpired(message, [restored, {
          action: 'Refresh session after reset', outcome: 'error', message: sessionError.message, httpStatus: sessionError.status
        }]);
      }
    } finally {
      submitting.current = false;
      setIsResetting(false);
    }
  };

  const openView = (next) => { setOpenRequest(null); setView(next); };

  if (user) {
    const views = [
      ["restaurants", user.role === "COURIER" ? "Deliveries" : "Restaurants", user.role === "COURIER" ? "bike" : "store"],
      ["map", "Map", "map"],
      ["history", "Orders", "receipt"]
    ];
    return (
      <div className="app-shell">
        <button className="skip-link" type="button" onClick={() => document.getElementById("content").focus()}>Skip to content</button>
        <header className="topbar">
          <div className="topbar-inner">
            <div className="brand"><Icon name="moon" size={22} /><span>Midnight Munchies</span></div>
            <nav className="view-switcher" aria-label="Dashboard views">
              {views.map(([id, label, icon]) => (
                <button key={id} type="button" disabled={isResetting} aria-pressed={view === id}
                  onClick={() => openView(id)}><Icon name={icon} /><span>{label}</span></button>
              ))}
            </nav>
            <div className="account">
              <span className="account-role" title={`Signed in as ${user.username}`}>{roleLabel(user.role)}</span>
              <button className="quiet-button" type="button" disabled={isSubmitting || isResetting} onClick={handleLogout}>Log out</button>
            </div>
          </div>
        </header>
        <div className="page" id="content" tabIndex={-1}>
        <div className={view === "restaurants" ? "page-heading" : "page-heading visually-hidden"}>
          <h1>{greeting()}</h1>
          <p>{TAGLINES[user.role]}</p>
        </div>
        {error && <p role="alert">{error}</p>}
        {resetNotice && <p className="notice" role="status">{resetNotice}</p>}
        {isResetting ? (
          <p role="status">Resetting simulator...</p>
        ) : (
          <React.Fragment key={dashboardVersion}>
            {view === "history" ? (
              <main><OrderHistory user={user} onSessionExpired={handleViewSessionExpired} /></main>
            ) : view === "map" ? (
              <main><MapPage key={`${user.id}:${user.role}`} user={user} onSessionExpired={handleViewSessionExpired}
                onOpenRestaurant={(restaurant, mode) => { setOpenRequest({ restaurantId: restaurant.id, view: mode }); setView("restaurants"); }} /></main>
            ) : (
              <>
                {user.role === "PLATFORM_OPERATOR" && (
                  <OperatorDashboard key={`${user.id}:operator`} onSessionExpired={handleViewSessionExpired} />
                )}
                {user.role === "COURIER"
                  ? <CourierDashboard key={`${user.id}:${user.role}`} user={user} onSessionExpired={handleViewSessionExpired} />
                  : <RestaurantList key={`${user.id}:${user.role}`} user={user} onSessionExpired={handleViewSessionExpired} initialOpen={openRequest}
                      onSeeAllOrders={() => openView("history")} />}
              </>
            )}
          </React.Fragment>
        )}
        <ResetControl user={user} pending={isSubmitting || isResetting} onReset={handleReset} />
        <OutputConsole />
        <Footer />
        </div>
      </div>
    );
  }

  return (
    <div className="landing">
      <div className="landing-hero">
        <div className="brand"><Icon name="moon" size={24} /><span>Midnight Munchies</span></div>
        <p className="landing-title">Late-night cravings, delivered.</p>
        <p className="landing-text">One order, four points of view: follow it from the menu to the kitchen, the courier and your door.</p>
      </div>
      <div className="landing-panel">
      <main className="auth-card">
        <h1>{isLogin ? "Welcome back" : "Create your account"}</h1>
        <p className="muted">{isLogin ? "Log in, or explore with a demo account." : "It only takes a moment."}</p>
        <form id="registration-form-container" onSubmit={handleSubmit}>
        {!isLogin && <section id="role-selection-container">
          <label htmlFor="role-selection">I am a</label>
          <select id="role-selection" name="role" value ={formData.role} onChange={handleChange} disabled={isSubmitting} required>
              <option value="">Choose a role</option>
              <option value="customer">Customer</option>
              <option value="courier">Courier</option>
              <option value="restaurant">Restaurant staff</option>
          </select>
        </section>}
          <div className="form-field">
            <label htmlFor="username">Username</label>
            <input id="username" type="text" autoComplete="username" autoCapitalize="none" spellCheck={false} name="username" value={formData.username} onChange={handleChange} disabled={isSubmitting} required />
          </div>
          <div className="form-field">
            <label htmlFor="password">Password</label>
            <input id="password" type="password" autoComplete={isLogin ? "current-password" : "new-password"} name="password" value={formData.password} onChange={handleChange} disabled={isSubmitting} required />
          </div>

            {!isLogin && formData.role === "restaurant" && (
            <>
              <div className="form-field">
                <label htmlFor="restaurant_name">Restaurant name</label>
                <input id="restaurant_name" type="text" autoComplete="organization" name="restaurant_name" value={formData.restaurant_name} onChange={handleChange} required />
              </div>
              <div className="form-field">
                <label htmlFor="menu">Menu file (optional)</label>
                <input id="menu" type="file" accept=".pdf,.doc,.docx,.txt" name="menu" onChange={handleFileChange} />
              </div>
              <div className="form-field">
                <label htmlFor="logo">Logo (optional)</label>
                <input id="logo" type="file" accept=".jpg,.jpeg,.png,.gif,.pdf" name="logo" onChange={handleFileChange} />
              </div>
            </>
          )}
          {error && <p role="alert">{error}</p>}
          <button className="primary-button" type="submit" disabled={isSubmitting}>
            {isSubmitting ? "Please wait..." : isLogin ? "Log in" : "Register"}
          </button>
          <button className="link-button" type="button" disabled={isSubmitting} onClick={() => { setIsLogin(!isLogin); setError(""); }}>
            {isLogin ? "Create an account" : "Use an existing account"}
          </button>
        </form>
        {isLogin && <section className="demo-accounts" aria-labelledby="demo-heading">
          <h2 id="demo-heading">Try the demo as</h2>
          <div>
            {DEMO_ACCOUNTS.map(([account, label, hint, icon]) => (
              <button key={account} type="button" disabled={isSubmitting} onClick={(event) => handleSubmit(event, account)}>
                <Icon name={icon} size={22} /><span><strong>{label}</strong><small>{hint}</small></span>
              </button>
            ))}
          </div>
        </section>}
      </main>
      <Footer />
      </div>
    </div>
  );
}

export default function RegistrationPage() {
  return <CommandLogProvider><RegistrationScreen /></CommandLogProvider>;
}
