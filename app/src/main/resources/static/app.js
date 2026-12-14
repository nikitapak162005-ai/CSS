// The access token lives only in this variable. It is never shown, logged, stored, or put in a URL.
let accessToken = null;

const byId = (id) => document.getElementById(id);

function newCorrelationId() {
  if (window.crypto && typeof window.crypto.randomUUID === "function") {
    return "page-" + window.crypto.randomUUID();
  }
  return "page-" + Date.now() + "-" + Math.floor(Math.random() * 1e6);
}

/** Sends one API call. Adds the token only when the user is signed in. */
async function callApi(method, path, body) {
  const headers = { "X-Correlation-Id": newCorrelationId() };
  if (body !== undefined) {
    headers["Content-Type"] = "application/json";
  }
  if (accessToken) {
    headers["Authorization"] = "Bearer " + accessToken;
  }
  const response = await fetch(path, {
    method,
    headers,
    body: body === undefined ? undefined : JSON.stringify(body),
  });
  let data = null;
  try {
    data = await response.json();
  } catch (notJson) {
    data = null;
  }
  return { status: response.status, data };
}

function showResult(label, result, extraLine) {
  const box = byId("result");
  box.replaceChildren();
  const failed = result.status >= 400;
  box.className = "result-body " + (failed ? "error" : "ok");

  addLine(box, label, "muted");
  addLine(box, "HTTP " + result.status, "big");
  if (failed && result.data) {
    addLine(box, "code: " + result.data.code);
    addLine(box, "message: " + result.data.message);
    addLine(box, "correlationId: " + result.data.correlationId);
  } else if (result.data && result.data.status) {
    addLine(box, "status: " + result.data.status);
    addLine(box, "business key: " + result.data.businessKey + " · id: " + result.data.id);
  }
  if (extraLine) {
    addLine(box, extraLine);
  }
}

function addLine(box, text, className) {
  const line = document.createElement("p");
  line.textContent = text;
  if (className) {
    line.className = className;
  }
  box.appendChild(line);
}

function showSignedIn(signedIn) {
  byId("login-form").hidden = signedIn;
  byId("signed-in").hidden = !signedIn;
}

function setCurrentStatus(text) {
  byId("current-status").textContent = text;
}

function suggestBusinessKey() {
  byId("business-key").value = "PR-" + Math.floor(1000 + Math.random() * 9000);
}

async function withButton(button, action) {
  button.disabled = true;
  try {
    await action();
  } catch (networkFailure) {
    showResult("Network", { status: 0, data: { code: "NETWORK", message: "the server did not answer", correlationId: "-" } });
  } finally {
    button.disabled = false;
  }
}

byId("login-form").addEventListener("submit", (event) => {
  event.preventDefault();
  const button = event.submitter || byId("login-form").querySelector("button");
  withButton(button, async () => {
    const login = await callApi("POST", "/api/v1/auth/login", {
      username: byId("username").value,
      password: byId("password").value,
    });
    byId("password").value = "";
    if (login.status !== 200) {
      accessToken = null;
      showResult("POST /api/v1/auth/login", login);
      return;
    }
    accessToken = login.data.accessToken;
    const me = await callApi("GET", "/api/me");
    if (me.status !== 200) {
      accessToken = null;
      showResult("GET /api/me", me);
      return;
    }
    const roles = me.data.authorities.map((authority) => authority.replace(/^ROLE_/, ""));
    byId("me-name").textContent = me.data.username;
    byId("me-role").textContent = roles.join(", ");
    byId("me-expiry").textContent = login.data.expiresIn + " seconds (" + login.data.expiresIn / 60 + " minutes)";
    showSignedIn(true);
    showResult("Signed in as " + me.data.username, me, "Role from GET /api/me: " + roles.join(", "));
  });
});

byId("logout").addEventListener("click", () => {
  accessToken = null;
  showSignedIn(false);
  byId("username").focus();
  const box = byId("result");
  box.className = "result-body";
  box.replaceChildren();
  addLine(box, "Signed out. The token was dropped, so the next API call has no token and gets 401.");
});

byId("create-form").addEventListener("submit", (event) => {
  event.preventDefault();
  const button = event.submitter || byId("create-form").querySelector("button");
  withButton(button, async () => {
    const created = await callApi("POST", "/api/v1/purchase-requests", {
      businessKey: byId("business-key").value,
      title: byId("title").value,
    });
    if (created.status === 201) {
      byId("request-id").value = created.data.id;
      setCurrentStatus(created.data.status);
      suggestBusinessKey();
    }
    showResult("POST /api/v1/purchase-requests", created);
  });
});

byId("read").addEventListener("click", (event) => {
  withButton(event.currentTarget, async () => {
    const id = byId("request-id").value.trim();
    const read = await callApi("GET", "/api/v1/purchase-requests/" + encodeURIComponent(id));
    if (read.status === 200) {
      setCurrentStatus(read.data.status);
    }
    showResult("GET /api/v1/purchase-requests/{id}", read);
  });
});

byId("approve").addEventListener("click", (event) => {
  withButton(event.currentTarget, async () => {
    const id = byId("request-id").value.trim();
    const path = "/api/v1/purchase-requests/" + encodeURIComponent(id);
    const approved = await callApi("POST", path + "/approve");
    if (approved.status === 200) {
      setCurrentStatus(approved.data.status);
      showResult("POST /api/v1/purchase-requests/{id}/approve", approved, "Approved by " + byId("me-name").textContent);
      return;
    }
    let extra;
    if (approved.status === 403 && accessToken) {
      // Read the row again to prove the refused call did not change it.
      const check = await callApi("GET", path);
      if (check.status === 200) {
        setCurrentStatus(check.data.status);
        extra = "Row unchanged: status is still " + check.data.status;
      }
    }
    showResult("POST /api/v1/purchase-requests/{id}/approve", approved, extra);
  });
});

suggestBusinessKey();
