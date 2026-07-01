import {
  collection,
  doc,
  addDoc,
  updateDoc,
  deleteDoc,
  setDoc,
  writeBatch,
  onSnapshot,
  query,
  orderBy,
  serverTimestamp,
} from "https://www.gstatic.com/firebasejs/10.13.0/firebase-firestore.js";
import { db } from "./firebase-init.js";
import { guardAdminPage, signOutUser } from "./auth.js";

const tbody = document.getElementById("serversBody");
const addForm = document.getElementById("addServerForm");

function hostnameFor(profileId) {
  return `${profileId}.dns.nextdns.io`;
}

function progressClass(used, cap) {
  const pct = cap > 0 ? used / cap : 0;
  if (pct >= 0.95) return "danger";
  if (pct >= 0.75) return "warn";
  return "";
}

function renderRow(id, data) {
  const used = data.queriesUsed ?? 0;
  const cap = data.queryCap ?? 300000;
  const pct = Math.min(100, Math.round((used / cap) * 100));
  const tr = document.createElement("tr");
  tr.dataset.id = id;
  tr.innerHTML = `
    <td>${data.name ?? ""}</td>
    <td>${data.hostname ?? hostnameFor(data.profileId)}</td>
    <td>
      <div class="row">
        <div class="progress ${progressClass(used, cap)}"><div style="width:${pct}%"></div></div>
        <span class="hint">${used.toLocaleString()} / ${cap.toLocaleString()}</span>
      </div>
      <div class="row" style="margin-top:6px;">
        <input type="number" class="usedInput" value="${used}" min="0" style="width:110px" />
        <button class="secondary saveUsedBtn">עדכן צריכה</button>
      </div>
    </td>
    <td>${data.priority ?? 0}</td>
    <td><span class="badge ${data.isActive ? "active" : "inactive"}">${data.isActive ? "פעיל" : "לא פעיל"}</span></td>
    <td>
      <div class="row">
        <button class="secondary setActiveBtn" ${data.isActive ? "disabled" : ""}>הפעל</button>
        <button class="secondary toggleEnabledBtn">${data.enabled === false ? "הפעל שרת" : "השבת שרת"}</button>
        <button class="danger deleteBtn">מחק</button>
      </div>
    </td>
  `;

  tr.querySelector(".saveUsedBtn").addEventListener("click", async () => {
    const newUsed = Number(tr.querySelector(".usedInput").value);
    await updateDoc(doc(db, "dnsServers", id), {
      queriesUsed: newUsed,
      updatedAt: serverTimestamp(),
    });
  });

  tr.querySelector(".setActiveBtn").addEventListener("click", async () => {
    // Exactly one server should be active at a time: clear the flag on
    // every other server in the same batch write.
    const batch = writeBatch(db);
    for (const [otherId] of currentServers) {
      batch.update(doc(db, "dnsServers", otherId), { isActive: otherId === id });
    }
    await batch.commit();
  });

  tr.querySelector(".toggleEnabledBtn").addEventListener("click", async () => {
    await updateDoc(doc(db, "dnsServers", id), { enabled: data.enabled === false });
  });

  tr.querySelector(".deleteBtn").addEventListener("click", async () => {
    if (!confirm(`למחוק את השרת "${data.name}"? פעולה זו בלתי הפיכה.`)) return;
    await deleteDoc(doc(db, "dnsServers", id));
  });

  return tr;
}

let currentServers = new Map();

function render() {
  tbody.innerHTML = "";
  const sorted = [...currentServers.entries()].sort(
    (a, b) => (a[1].priority ?? 0) - (b[1].priority ?? 0)
  );
  for (const [id, data] of sorted) {
    tbody.appendChild(renderRow(id, data));
  }
}

guardAdminPage(() => {
  document.getElementById("signOutBtn").addEventListener("click", () => signOutUser());

  const q = query(collection(db, "dnsServers"), orderBy("priority"));
  onSnapshot(q, (snap) => {
    currentServers = new Map(snap.docs.map((d) => [d.id, d.data()]));
    render();
  });

  addForm.addEventListener("submit", async (e) => {
    e.preventDefault();
    const name = document.getElementById("newName").value.trim();
    const profileId = document.getElementById("newProfileId").value.trim();
    const apiKey = document.getElementById("newApiKey").value.trim();
    const priority = Number(document.getElementById("newPriority").value || 0);
    if (!name || !profileId) return;

    const docRef = await addDoc(collection(db, "dnsServers"), {
      name,
      profileId,
      hostname: hostnameFor(profileId),
      queriesUsed: 0,
      queryCap: 300000,
      isActive: false,
      enabled: true,
      priority,
      notes: "",
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });

    if (apiKey) {
      await setDoc(doc(db, "dnsServers", docRef.id, "private", "secrets"), {
        nextDnsApiKey: apiKey,
      });
    }

    addForm.reset();
  });
});
