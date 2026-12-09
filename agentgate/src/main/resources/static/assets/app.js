// Shared helpers for the AgentGate pages. The access token is kept only
// in sessionStorage of this tab. Get one with: ./scripts/token.sh agentgate-admin
const AG = {
  token() {
    try { return sessionStorage.getItem('agentgate.token') || ''; } catch (e) { return AG._t || ''; }
  },
  setToken(value) {
    try { sessionStorage.setItem('agentgate.token', value.trim()); } catch (e) { AG._t = value.trim(); }
  },
  async api(method, path, body) {
    const headers = { 'Authorization': 'Bearer ' + AG.token() };
    if (body !== undefined) headers['Content-Type'] = 'application/json';
    const response = await fetch(path, { method, headers, body: body === undefined ? undefined : JSON.stringify(body) });
    const text = await response.text();
    let data = text;
    try { data = text ? JSON.parse(text) : null; } catch (e) { /* not JSON */ }
    if (!response.ok) {
      const error = new Error((data && data.detail) || ('HTTP ' + response.status));
      error.status = response.status; error.data = data; throw error;
    }
    return data;
  },
  show(id, value) {
    document.getElementById(id).textContent = typeof value === 'string' ? value : JSON.stringify(value, null, 2);
  },
  esc(value) {
    return String(value ?? '').replace(/[&<>"']/g, c => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
  },
  tokenBox() {
    const input = document.getElementById('token');
    if (!input) return;
    input.value = AG.token();
    input.addEventListener('change', () => AG.setToken(input.value));
  }
};
document.addEventListener('DOMContentLoaded', AG.tokenBox);
