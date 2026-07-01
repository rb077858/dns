import {
  collection,
  doc,
  setDoc,
  updateDoc,
  deleteDoc,
  onSnapshot,
  query,
  orderBy,
  serverTimestamp,
} from "https://www.gstatic.com/firebasejs/10.13.0/firebase-firestore.js";
import { db } from "./firebase-init.js";
import { guardAdminPage, signOutUser, ADMIN_EMAIL } from "./auth.js";

const tbody = document.getElementById("usersBody");
const addForm = document.getElementById("addUserForm");

function renderRow(email, data) {
  const tr = document.createElement("tr");
  tr.innerHTML = `
    <td>${email}</td>
    <td>${data.displayName ?? ""}</td>
    <td><span class="badge ${data.enabled === false ? "inactive" : "active"}">${data.enabled === false ? "מושבת" : "פעיל"}</span></td>
    <td>
      <div class="row">
        <button class="secondary toggleBtn">${data.enabled === false ? "הפעל" : "השבת"}</button>
        <button class="danger deleteBtn">מחק</button>
      </div>
    </td>
  `;

  tr.querySelector(".toggleBtn").addEventListener("click", async () => {
    await updateDoc(doc(db, "allowedUsers", email), { enabled: data.enabled === false });
  });

  tr.querySelector(".deleteBtn").addEventListener("click", async () => {
    if (!confirm(`להסיר את הגישה של ${email}?`)) return;
    await deleteDoc(doc(db, "allowedUsers", email));
  });

  return tr;
}

guardAdminPage((adminUser) => {
  document.getElementById("signOutBtn").addEventListener("click", () => signOutUser());

  const q = query(collection(db, "allowedUsers"), orderBy("addedAt", "desc"));
  onSnapshot(q, (snap) => {
    tbody.innerHTML = "";
    snap.forEach((d) => tbody.appendChild(renderRow(d.id, d.data())));
  });

  addForm.addEventListener("submit", async (e) => {
    e.preventDefault();
    const email = document.getElementById("newEmail").value.trim().toLowerCase();
    const displayName = document.getElementById("newDisplayName").value.trim();
    if (!email) return;

    await setDoc(doc(db, "allowedUsers", email), {
      email,
      displayName: displayName || null,
      enabled: true,
      addedAt: serverTimestamp(),
      addedBy: ADMIN_EMAIL,
    });

    addForm.reset();
  });
});
