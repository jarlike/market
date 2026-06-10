const TOKEN_KEY = "gb_user_gateway_token";
const NAME_KEY = "gb_user_gateway_name";

function $(id) {
  return document.getElementById(id);
}

function apiBase() {
  return ($("apiBase").value || "http://localhost:9000").replace(/\/+$/, "");
}

function token() {
  return localStorage.getItem(TOKEN_KEY) || "";
}

function show(title, payload) {
  $("output").textContent = title + "\n\n" + JSON.stringify(payload, null, 2);
}

function refreshWho() {
  const name = localStorage.getItem(NAME_KEY);
  $("who").textContent = name ? "当前登录: " + name : "未登录";
  $("tokenBox").textContent = token() || "暂无 token";
}

async function request(path, options) {
  const opts = options || {};
  const headers = Object.assign({}, opts.headers || {});
  const savedToken = opts.withToken === false ? "" : token();
  if (savedToken) {
    headers.Authorization = "Bearer " + savedToken;
  }
  if (opts.body !== undefined) {
    headers["Content-Type"] = "application/json";
  }

  const response = await fetch(apiBase() + path, {
    method: opts.method || "GET",
    headers,
    body: opts.body,
  });

  const text = await response.text();
  let data;
  try {
    data = text ? JSON.parse(text) : null;
  } catch (e) {
    data = text;
  }

  return {
    gateway: apiBase(),
    path,
    status: response.status,
    ok: response.ok,
    data,
  };
}

async function safeRun(title, fn) {
  try {
    const result = await fn();
    show(title, result);
    return result;
  } catch (e) {
    show(title + "失败", {
      message: e.message,
      gateway: apiBase(),
      hint: "请确认网关 9000、用户服务 8093 已重启，并且网关路由 USER_URI 指向当前用户服务。",
    });
  }
}

async function doRegister() {
  return safeRun("注册响应", () => request("/api/v1/user/register", {
    method: "POST",
    withToken: false,
    body: JSON.stringify({
      username: $("reg_username").value.trim(),
      password: $("reg_password").value,
      nickname: $("reg_nickname").value.trim(),
    }),
  }));
}

async function doLogin() {
  return safeRun("登录响应", async () => {
    const result = await request("/api/v1/user/login", {
      method: "POST",
      withToken: false,
      body: JSON.stringify({
        username: $("login_username").value.trim(),
        password: $("login_password").value,
      }),
    });

    if (result.data && result.data.code === "0000" && result.data.data && result.data.data.token) {
      localStorage.setItem(TOKEN_KEY, result.data.data.token);
      localStorage.setItem(NAME_KEY, result.data.data.nickname || result.data.data.username);
      refreshWho();
    }
    return result;
  });
}

async function doInfo() {
  return safeRun("当前用户响应", () => request("/api/v1/user/info"));
}

async function doList() {
  return safeRun("用户列表响应", () => request("/api/v1/user/list", { withToken: false }));
}

async function doPersistence() {
  return safeRun("持久化状态响应", () => request("/api/v1/user/persistence", { withToken: false }));
}

async function doUnauthorized() {
  return safeRun("无 token 响应", () => request("/api/v1/user/info", { withToken: false }));
}

async function doCustom() {
  const method = $("custom_method").value.trim().toUpperCase() || "GET";
  const path = $("custom_path").value.trim() || "/";
  const body = $("custom_body").value.trim();
  return safeRun("自定义请求响应", () => request(path, {
    method,
    body: method === "GET" || !body ? undefined : body,
  }));
}

function fillLogin() {
  $("custom_method").value = "POST";
  $("custom_path").value = "/api/v1/user/login";
  $("custom_body").value = JSON.stringify({
    username: "admin",
    password: "123456",
  }, null, 2);
}

function logout() {
  localStorage.removeItem(TOKEN_KEY);
  localStorage.removeItem(NAME_KEY);
  refreshWho();
  show("已清空 token", { token: null });
}

refreshWho();
