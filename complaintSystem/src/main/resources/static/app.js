"use strict";
const $ = (s) => document.querySelector(s),
  app = $("#app"),
  nav = $("#nav"),
  modal = $("#modal");
const esc = (s) =>
  String(s ?? "")
    .replaceAll("&", "&amp;")
    .replaceAll("<", "&lt;")
    .replaceAll(">", "&gt;")
    .replaceAll('"', "&quot;")
    .replaceAll("'", "&#39;");
let demo = false,
  token = "",
  me,
  departments = [],
  page = 0,
  timer;
const stamp = (s) => new Date(s).toLocaleString("en-IN", { dateStyle: "medium", timeStyle: "short" });
const pretty = (s) =>
  s
    .replaceAll("_", " ")
    .toLowerCase()
    .replace(/^./, (x) => x.toUpperCase());
const badge = (t) => `<span class="badge ${t.status}">${pretty(t.status)}</span>`;
const field = (label, name, options = "") =>
  `<label>${label}<input name="${name}" required ${options}></label>`;
const password = () =>
  field(
    "Password",
    "password",
    'type="password" minlength="10" maxlength="64" autocomplete="new-password" placeholder="At least 10 characters"',
  );
const account = () =>
  field("Full name", "name", 'maxlength="100"') +
  field("Email", "email", 'type="email" maxlength="254"') +
  field("District", "district", 'maxlength="80"') +
  password();
const options = (key = "id") =>
  departments.map((d) => `<option value="${esc(d[key])}">${esc(d.name)}</option>`).join("");
function alertUser(msg) {
  if (modal.open) {
    const el = $("#error");
    el.hidden = false;
    el.textContent = msg;
    el.scrollIntoView({ block: "nearest" });
    return;
  }
  const el = $("#message");
  el.textContent = msg;
  el.hidden = false;
  clearTimeout(timer);
  timer = setTimeout(() => (el.hidden = true), 5500);
}
function action(f) {
  return async (e) => {
    e.preventDefault();
    const btn = e.submitter || e.currentTarget;
    btn.disabled = true;
    try {
      await f(e);
    } catch (error) {
      alertUser(error.message);
    } finally {
      btn.disabled = false;
    }
  };
}
function bind(selector, fn) {
  $(selector).onclick = action(fn);
}
function form(selector, fn) {
  $(selector).onsubmit = action((e) => fn(Object.fromEntries(new FormData(e.currentTarget))));
}
function popup(title, html) {
  modal.innerHTML = `<div class="split"><h2 id="heading">${esc(title)}</h2><button id="close" aria-label="Close">Close</button></div>${html}<p id="error" class="error" role="alert" hidden></p>`;
  $("#close").onclick = () => modal.close();
  if (!modal.open) modal.showModal();
}
async function api(path, method = "GET", body, download = false) {
  const headers = token ? { Authorization: "Bearer " + token } : {};
  if (body && !(body instanceof FormData)) {
    headers["Content-Type"] = "application/json";
    body = JSON.stringify(body);
  }
  const r = await fetch("/api/" + path, { method, headers, body });
  if (!r.ok) {
    if (r.status === 401 && token) {
      signOut();
      throw Error("Session expired. Sign in again.");
    }
    const info = await r.json().catch(() => ({}));
    throw Error(
      info.fields?.join(" · ") ||
        info.detail ||
        (r.status === 401 ? "Check your login details." : "Request failed (" + r.status + ")."),
    );
  }
  return download ? r.blob() : r.json();
}
function signOut() {
  token = "";
  me = null;
  page = 0;
  modal.close();
  start();
}
function start(register = false) {
  nav.innerHTML = demo
    ? '<span class="badge RESOLVED">Local demo</span><a href="/docs" target="_blank" rel="noopener">API docs</a>'
    : "";
  app.innerHTML = `<div class="welcome"><section class="hero">
    <div class="eyebrow">CIVIC REQUESTS</div><h1>Report a problem.<br><em>Follow the fix.</em></h1>
    <p>Raise a neighbourhood issue, track the response and rate the work once it’s done.</p>
    <svg viewBox="0 0 500 210" aria-hidden="true">
      <circle cx="368" cy="69" r="50" fill="#ffce83"/>
      <path d="M0 155 Q75 67 161 139 T321 137 Q417 66 500 148V185H0Z" fill="#c9e4d8"/>
      <path d="M42 181V88h74v93M395 179V103h59v76" fill="#87b9ab"/>
      <path d="M51 100h54m-54 16h54m-54 16h54m-54 16h54m301-30h39m-39 16h39m-39 16h39" stroke="#f6f8f7" stroke-width="6" stroke-dasharray="10 5"/>
      <path d="M139 173V85h210v88Z" fill="#f7e9cb"/>
      <path d="m120 85 124-61 124 61z" fill="#006554"/>
      <path d="M244 31V5h36v16h-36" fill="#ec915c"/>
      <circle cx="244" cy="62" r="10" fill="#f6f8f7"/>
      <path stroke="#49897d" stroke-width="17" d="M164 100v68m36-68v68m88-68v68m36-68v68"/>
      <path d="M227 170v-42a17 17 0 0 1 34 0v42M132 168h224v12H132Z" fill="#184b47"/>
      <path d="M1 181h498" stroke="#235d54" stroke-width="4"/>
      <g fill="#2d8d72"><ellipse cx="117" cy="137" rx="22" ry="33"/><ellipse cx="383" cy="139" rx="24" ry="32"/></g>
      <path stroke="#164a43" stroke-width="5" d="M117 141v38m266-38v38"/>
      <path d="M35 199h430" stroke="#99b6af" stroke-width="2" stroke-dasharray="26 13"/>
    </svg>
  </section><section class="panel"><h2>${register ? "Create a citizen account" : "Sign in to JanSeva"}</h2>
  <form id="auth">${register ? account() : field("Email or mobile number", "identifier", 'autocomplete="username"') + field("Password", "password", 'type="password" autocomplete="current-password"')}
  <button class="primary">${register ? "Create account" : "Sign in"}</button></form>
  <button class="link" id="switch">${register ? "Already registered? Sign in" : "Create a citizen account →"}</button>
  ${
    demo && !register
      ? `<div class="demo"><h3>Try a demo account</h3>
  <div class="row">${["Citizen", "Officer", "Senior", "Admin"].map((role) => `<button data-role="${role}">${role}</button>`).join("")}</div>
  <small>Use Roads and Transport in Buxar to see automatic assignment. Demo records reset on restart.</small></div>`
      : ""
  }
  </section></div>`;
  bind("#switch", () => start(!register));
  form("#auth", async (data) => {
    if (register) {
      await api("auth/register", "POST", data);
      data = { identifier: data.email, password: data.password };
    }
    await login(data);
  });
  document
    .querySelectorAll("[data-role]")
    .forEach(
      (btn) =>
        (btn.onclick = action(() =>
          login({
            identifier: btn.dataset.role.toLowerCase() + "@demo.test",
            password: "Demo-local-2026",
          }),
        )),
    );
}
async function login(data) {
  const session = await api("auth/login", "POST", data);
  token = session.token;
  me = session.user;
  departments = await api("departments");
  nav.innerHTML = `<small>${esc(me.name)} · ${pretty(me.role)}</small><button id="updates">Updates</button><button id="logout">Sign out</button>`;
  bind("#logout", signOut);
  bind("#updates", async () => {
    const rows = await api("notifications");
    popup(
      "Updates",
      rows
        .map((n) => `<div class="section"><small>${stamp(n.at)}</small><p>${esc(n.message)}</p></div>`)
        .join("") || "<p>No updates yet.</p>",
    );
  });
  app.innerHTML = `<div class="split"><h1>${me.role === "CITIZEN" ? "My complaints" : "Complaint desk"}</h1>
  ${me.role === "CITIZEN" ? '<button class="primary" id="create">+ New complaint</button>' : me.role === "ADMIN" ? '<button id="staff">Add staff member</button>' : ""}</div>
  <form class="filters" id="filters"><input name="q" aria-label="Search" placeholder="Search title or description">
  <select name="status" aria-label="Status"><option value="">All statuses</option>
  <option value="PENDING">Pending</option><option value="IN_PROGRESS">In progress</option><option value="RESOLVED">Resolved</option></select>
  <select name="departmentId" aria-label="Department"><option value="">All departments</option>${options()}</select>
  <button class="primary">Filter</button></form><div id="results"></div>`;
  if ($("#staff")) bind("#staff", staff);
  if ($("#create")) bind("#create", create);
  form("#filters", () => refresh(0));
  await refresh(0);
}
async function refresh(i = page) {
  const params = new URLSearchParams(new FormData($("#filters")));
  for (const key of ["status", "departmentId", "q"]) if (!params.get(key)) params.delete(key);
  params.set("page", i);
  const data = await api("complaints?" + params);
  if (!data.items.length && i > 0) return refresh(i - 1);
  page = i;
  $("#results").innerHTML = data.items.length
    ? data.items
        .map(
          (t) => `<button class="ticket" data-id="${t.id}"><em>#${t.id}</em>
    <div><strong>${esc(t.title)}</strong><small>${esc(t.department)} · ${esc(t.district)} · ${esc(t.officer || "Awaiting assignment")}${t.escalation ? " · Escalation " + t.escalation : ""}</small></div>${badge(t)}</button>`,
        )
        .join("") +
      `<div class="split"><small>${data.total} result(s) · Page ${page + 1} of ${data.pages}</small><div class="row"><button id="prev" ${!page ? "disabled" : ""}>Previous</button><button id="next" ${page + 1 >= data.pages ? "disabled" : ""}>Next</button></div></div>`
    : `<div class="empty panel"><h2>No complaints found</h2><p>${me.role === "CITIZEN" ? "Submit a new complaint or adjust your filters." : "Assigned requests matching the filters will appear here."}</p></div>`;
  document
    .querySelectorAll("[data-id]")
    .forEach((btn) => (btn.onclick = action(() => detail(btn.dataset.id))));
  if ($("#prev")) {
    bind("#prev", () => refresh(page - 1));
    bind("#next", () => refresh(page + 1));
  }
}
function create() {
  popup(
    "New complaint",
    `<form id="new">${field("Title", "title", 'minlength="4" maxlength="150"')}
    <label>Category<select name="category">${options("code")}</select></label>
    ${field("District", "district", 'maxlength="80" value="' + esc(me.district) + '"')}
    <label>Description<textarea name="description" minlength="10" maxlength="4000" required></textarea></label>
    <small>You can attach documents after submission.</small><button class="primary">Submit complaint</button></form>`,
  );
  form("#new", async (input) => {
    const t = await api("complaints", "POST", input);
    modal.close();
    $("#filters").reset();
    await refresh(0);
    await detail(t.id);
  });
}
function staff() {
  popup(
    "New staff member",
    `<form id="new">${account()}<label>Department<select name="departmentId">${options()}</select></label>
    <label>Role<select name="role"><option>OFFICER</option><option>SENIOR</option></select></label><button class="primary">Add staff member</button></form>`,
  );
  form("#new", async ({ role, departmentId, ...account }) => {
    await api("staff", "POST", { role, departmentId: Number(departmentId), account });
    modal.close();
    alertUser("Account created.");
  });
}
async function detail(id) {
  const url = "complaints/" + id;
  const d = await api(url),
    t = d.ticket,
    owner = me.role === "CITIZEN",
    active = t.status !== "RESOLVED";
  const next = t.status === "PENDING" ? "IN_PROGRESS" : "RESOLVED";
  const staff =
    me.role === "ADMIN" && active
      ? (await api("staff")).filter(
          (s) =>
            s.role === "OFFICER" &&
            s.department === t.department &&
            s.district.toLowerCase() === t.district.toLowerCase(),
        )
      : [];
  popup(
    "Complaint #" + id,
    `<div class="split"><h3>${esc(t.title)}</h3>${badge(t)}</div>
    <small>${esc(t.department)} · ${esc(t.district)} · ${esc(t.officer || "Awaiting assignment")}</small>
    <p class="section">${esc(d.description)}</p>
    <section class="section"><h3>Timeline</h3><ol class="timeline">${d.history.map((e) => `<li><b>${pretty(e.action)}</b> · <small>${stamp(e.at)}</small><p>${esc(e.note)}</p></li>`).join("")}</ol></section>
    ${d.attachments.map((a) => `<button data-file="${a.id}">Download file #${a.id} (${esc(a.mediaType)})</button>`).join(" ")}
    ${owner && active && d.attachments.length < 3 ? '<form id="attach"><label>Evidence · PDF, JPEG or PNG up to 5 MB<input type="file" name="file" accept="image/jpeg,image/png,application/pdf" required></label><button>Upload file</button></form>' : ""}
    ${staff.length ? `<form id="assign"><label>Officer<select name="officerId">${staff.map((s) => `<option value="${s.id}">${esc(s.name)}</option>`).join("")}</select></label><button>Assign officer</button></form>` : ""}
    ${!owner && active ? `<form id="change">${field("Update for the citizen", "note", 'maxlength="1500"')}<button class="primary">${next === "RESOLVED" ? "Resolve complaint" : "Start work"}</button></form>` : ""}
    ${
      d.rating
        ? `<p class="section">Rating · ${d.rating.stars}/5 — ${esc(d.rating.feedback)}</p>`
        : !active && owner
          ? `<form id="rate"><label>Service rating<select name="stars">${[5, 4, 3, 2, 1].map((s) => `<option value="${s}">${s} / 5</option>`).join("")}</select></label>${field("Feedback", "feedback", 'maxlength="1000"')}<button class="primary">Send feedback</button></form>`
          : ""
    }`,
  );
  async function update(path, method, data) {
    await api(url + path, method, data);
    await refresh();
    await detail(id);
  }
  if ($("#change")) form("#change", ({ note }) => update("/status", "PATCH", { status: next, note }));
  if ($("#rate"))
    form("#rate", ({ stars, feedback }) =>
      update("/rating", "POST", { stars: Number(stars), feedback }),
    );
  if ($("#assign"))
    form("#assign", ({ officerId }) => update("/assignment", "PATCH", { officerId: Number(officerId) }));
  if ($("#attach")) form("#attach", () => update("/attachments", "POST", new FormData($("#attach"))));
  document.querySelectorAll("[data-file]").forEach(
    (btn) =>
      (btn.onclick = action(async () => {
        const file = await api(url + "/attachments/" + btn.dataset.file, "GET", null, true);
        const link = document.createElement("a");
        link.href = URL.createObjectURL(file);
        link.download = "evidence-" + btn.dataset.file + "." + file.type.split("/")[1];
        link.click();
        setTimeout(() => URL.revokeObjectURL(link.href), 10000);
      })),
  );
}
api("info")
  .then((data) => {
    demo = data.demo;
    start();
  })
  .catch((e) => alertUser(e.message));
