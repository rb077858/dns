import {
  GoogleAuthProvider,
  signInWithPopup,
  signOut,
  onAuthStateChanged,
} from "https://www.gstatic.com/firebasejs/10.13.0/firebase-auth.js";
import { auth } from "./firebase-init.js";

// The only Google account allowed to use this admin panel.
// Real enforcement lives in firestore.rules — this is UX only.
export const ADMIN_EMAIL = "rb077858@gmail.com";

export async function signInWithGoogle() {
  const provider = new GoogleAuthProvider();
  const result = await signInWithPopup(auth, provider);
  return result.user;
}

export function signOutUser() {
  return signOut(auth);
}

// Use on every protected page (servers.html, users.html). Redirects to the
// login page if the signed-in user isn't the admin; otherwise calls back.
export function guardAdminPage(onAdminReady) {
  onAuthStateChanged(auth, (user) => {
    if (!user) {
      window.location.replace("index.html");
      return;
    }
    if (user.email !== ADMIN_EMAIL) {
      signOutUser().finally(() => window.location.replace("index.html?err=unauthorized"));
      return;
    }
    onAdminReady(user);
  });
}
