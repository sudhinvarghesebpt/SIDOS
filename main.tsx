import { FormEvent, useEffect, useState } from "react";
import { createRoot } from "react-dom/client";
import { initializeApp } from "firebase/app";
import { getAuth, onAuthStateChanged, signInWithEmailAndPassword, signOut } from "firebase/auth";
import { collection, doc, getFirestore, onSnapshot, query, setDoc, where } from "firebase/firestore";
import config from "./firebaseConfig.json";

const app = initializeApp(config), auth = getAuth(app), db = getFirestore(app);
type Row = Record<string, any>;
const field = (e: FormEvent<HTMLFormElement>) => { e.preventDefault(); const f = new FormData(e.currentTarget); return (k: string) => String(f.get(k)); };

function App() {
  const [uid, setUid] = useState<string>();
  const [rows, setRows] = useState<Row[]>([]);
  const [msg, setMsg] = useState("");
  useEffect(() => onAuthStateChanged(auth, u => setUid(u?.uid)), []);
  useEffect(() => {
    setRows([]);
    if (!uid) return;
    return onSnapshot(query(collection(db, "sessions"), where("physioId", "==", uid)),
      s => setRows(s.docs.map((d): Row => ({ id: d.id, ...d.data() })).sort((a, b) => b.createdAt - a.createdAt)),
      e => setMsg(e.message));
  }, [uid]);

  if (!uid) return <form onSubmit={e => { const v = field(e); signInWithEmailAndPassword(auth, v("email"), v("password")).catch(x => setMsg(x.message)); }}>
    <h1>Physiotherapist log in</h1>
    <input name="email" type="email" placeholder="Email" required /> <input name="password" type="password" placeholder="Password" required /> <button>Log in</button><p>{msg}</p>
  </form>;

  return <main>
    <h1>Smart Rehab dashboard</h1><button onClick={() => signOut(auth)}>Log out</button>
    <h2>Prescribe elbow flexion</h2>
    <form onSubmit={e => { const v = field(e);
      if (+v("target") > +v("max")) return setMsg("Target must not exceed the limit.");
      setDoc(doc(db, "prescriptions", v("patient")), { targetDeg: +v("target"), maxDeg: +v("max"), reps: +v("reps"), physioId: uid })
        .then(() => setMsg("Prescription saved."), x => setMsg(x.message)); }}>
      <input name="patient" placeholder="Patient user ID" required />
      {[["target", "Target °"], ["max", "Limit °"], ["reps", "Repetitions"]].map(([n, p]) => <input key={n} name={n} type="number" min="1" max={n === "reps" ? 100 : 150} placeholder={p} required />)}
      <button>Save prescription</button>
    </form><p role="status">{msg}</p>
    <h2>Sessions</h2>
    <p>Angles are unvalidated estimates of forearm inclination, not goniometric elbow ROM.</p>
    {rows.length === 0 ? <p>No sessions yet. They appear here after a patient saves one.</p> :
      <div style={{ overflowX: "auto" }}><table><thead><tr>{["Date", "Patient", "Side", "Valid", "Incomplete", "Max °", "Min °", "Peak °/s", "Seconds", "Sample gaps"].map(h => <th key={h}>{h}</th>)}</tr></thead>
        <tbody>{rows.map(r => <tr key={r.id}>{[new Date(r.createdAt).toLocaleString(), r.patientCode, r.side, r.validReps, r.incompleteReps, r.maxDeg.toFixed(0), r.minDeg.toFixed(0), r.peakDegPerSec.toFixed(0), r.durationSec.toFixed(0), r.sampleGaps].map((c, i) => <td key={i}>{c}</td>)}</tr>)}</tbody></table></div>}
    <style>{`body{font-family:system-ui;margin:24px;color:#0b2a4a}h1,h2{color:#0b2a4a}button{background:#00796b;color:#fff;border:0;border-radius:4px;padding:8px 14px}input{padding:7px;margin:4px}td,th{padding:8px 12px;border-bottom:1px solid #cdd;text-align:left}`}</style>
  </main>;
}
createRoot(document.getElementById("root")!).render(<App />);
