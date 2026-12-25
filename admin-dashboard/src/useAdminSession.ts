import { useEffect, useState } from "react";
import {
  onAuthStateChanged,
  sendEmailVerification,
  signInWithEmailAndPassword,
  signOut,
  type User
} from "firebase/auth";
import { auth, firebaseConfigured } from "./firebase";
import { activateInvitedAdminAccess } from "./adminApi";

export type AdminRole = "super_admin" | "finance" | "kyc" | "moderation";
type SessionState = "checking" | "signed_out" | "allowed" | "denied" | "unconfigured";

export function useAdminSession() {
  const [state, setState] = useState<SessionState>(firebaseConfigured ? "checking" : "unconfigured");
  const [user, setUser] = useState<User | null>(null);
  const [role, setRole] = useState<AdminRole | null>(null);

  useEffect(() => {
    if (!auth) return;
    return onAuthStateChanged(auth, async (nextUser) => {
      setUser(nextUser);
      setRole(null);
      if (!nextUser) {
        setState("signed_out");
        return;
      }
      try {
        const token = await nextUser.getIdTokenResult(true);
        const claims = token.claims;
        const candidate = claims.adminRole;
        const validRole = candidate === "super_admin" || candidate === "finance" ||
          candidate === "kyc" || candidate === "moderation";
        if (claims.admin === true && validRole) {
          setRole(candidate);
          setState("allowed");
        } else {
          setState("denied");
        }
      } catch {
        setState("denied");
      }
    });
  }, []);

  const login = async (email: string, password: string) => {
    if (!auth) throw new Error("Firebase web configuration is missing.");
    await signInWithEmailAndPassword(auth, email.trim(), password);
  };

  const activateInvitation = async () => {
    if (!auth?.currentUser) throw new Error("Sign in with the invited email account first.");
    await auth.currentUser.getIdToken(true);
    await activateInvitedAdminAccess();
    await auth.currentUser.getIdToken(true);
    window.location.reload();
  };

  const sendVerificationEmail = async () => {
    if (!auth?.currentUser) throw new Error("Sign in with the invited email account first.");
    await sendEmailVerification(auth.currentUser);
  };

  const logout = async () => {
    if (auth) await signOut(auth);
  };

  return { state, user, role, login, logout, activateInvitation, sendVerificationEmail };
}
