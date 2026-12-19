// Supabase Edge Function (Deno): Pix Automático via Mercado Pago + Webhook + Liberação no Firestore
// Deploy: supabase functions deploy pix --no-verify-jwt
//
// Variáveis de ambiente obrigatórias no Supabase (Edge Function Secrets):
//   MERCADOPAGO_ACCESS_TOKEN     = APP_USR-... (Token de Produção do Mercado Pago)
//   FIREBASE_SERVICE_ACCOUNT_JSON = {...}      (JSON da conta de serviço do Firebase/GCP)
//   FIREBASE_PROJECT_ID          = gen-lang-client-0003693093 (opcional se já vier no JSON)
//   FIREBASE_DATABASE_ID         = ai-studio-android-movflix-7823385b-3691-4ec3-9463-bd5a1df7eba5
//   MERCADOPAGO_WEBHOOK_SECRET   = ... (opcional, recomendado)

const DEFAULT_PROJECT_ID = "gen-lang-client-0003693093";
const DEFAULT_DATABASE_ID = "ai-studio-android-movflix-7823385b-3691-4ec3-9463-bd5a1df7eba5";
const DEFAULT_WEBHOOK_URL = "https://qdrpsdmdewlhueuzlqxo.supabase.co/functions/v1/pix";
const DAY_MS = 86_400_000;
const BRT_OFFSET_MS = -3 * 3_600_000;

function addCalendarPeriodBrtEndOfDay(baseMs: number, diasOuMes: number): number {
  if (diasOuMes <= 0) return baseMs;
  const brt = new Date(baseMs + BRT_OFFSET_MS);
  const year = brt.getUTCFullYear();
  const month = brt.getUTCMonth();
  const day = brt.getUTCDate();

  let targetYear = year;
  let targetMonth = month;
  let targetDay = day;

  if (diasOuMes === 365) {
    targetYear += 1;
  } else if (diasOuMes % 30 === 0) {
    const addMonths = Math.trunc(diasOuMes / 30);
    const totalMonths = month + addMonths;
    targetYear = year + Math.floor(totalMonths / 12);
    targetMonth = totalMonths % 12;
  } else {
    const d = new Date(Date.UTC(year, month, day + diasOuMes, 23, 59, 59, 999));
    return d.getTime() - BRT_OFFSET_MS;
  }

  const lastDayOfTargetMonth = new Date(Date.UTC(targetYear, targetMonth + 1, 0)).getUTCDate();
  targetDay = Math.min(day, lastDayOfTargetMonth);
  const eodUtcMs = Date.UTC(targetYear, targetMonth, targetDay, 23, 59, 59, 999);
  return eodUtcMs - BRT_OFFSET_MS;
}

const CORS_HEADERS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, content-type, x-client-info, apikey",
  "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
};

function jsonResp(data: unknown, status = 200): Response {
  return new Response(JSON.stringify(data), {
    status,
    headers: { ...CORS_HEADERS, "Content-Type": "application/json; charset=utf-8" },
  });
}

function b64UrlEncodeBytes(bytes: Uint8Array): string {
  let bin = "";
  for (let i = 0; i < bytes.length; i++) bin += String.fromCharCode(bytes[i]);
  return btoa(bin).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

function b64UrlEncodeStr(str: string): string {
  return b64UrlEncodeBytes(new TextEncoder().encode(str));
}

function b64UrlDecodeBytes(str: string): Uint8Array {
  const pad = str.length % 4 === 0 ? "" : "=".repeat(4 - (str.length % 4));
  const b64 = str.replace(/-/g, "+").replace(/_/g, "/") + pad;
  const bin = atob(b64);
  const out = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
  return out;
}

function pemToArrayBuffer(pem: string): ArrayBuffer {
  const clean = pem
    .replace(/-----BEGIN PRIVATE KEY-----/g, "")
    .replace(/-----END PRIVATE KEY-----/g, "")
    .replace(/\s+/g, "");
  const bin = atob(clean);
  const bytes = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) bytes[i] = bin.charCodeAt(i);
  return bytes.buffer;
}

interface ServiceAccount {
  project_id: string;
  client_email: string;
  private_key: string;
}

function getServiceAccount(): ServiceAccount {
  const raw = Deno.env.get("FIREBASE_SERVICE_ACCOUNT_JSON") ?? "";
  if (!raw.trim()) {
    throw new Error("Segredo FIREBASE_SERVICE_ACCOUNT_JSON não configurado no Supabase.");
  }
  return JSON.parse(raw) as ServiceAccount;
}

let cachedGoogleToken: { token: string; expMs: number } | null = null;

async function getGoogleAccessToken(sa: ServiceAccount): Promise<string> {
  const now = Date.now();
  if (cachedGoogleToken && now < cachedGoogleToken.expMs - 60_000) {
    return cachedGoogleToken.token;
  }

  const nowSec = Math.floor(now / 1000);
  const header = b64UrlEncodeStr(JSON.stringify({ alg: "RS256", typ: "JWT" }));
  const payload = b64UrlEncodeStr(JSON.stringify({
    iss: sa.client_email,
    scope: "https://www.googleapis.com/auth/datastore",
    aud: "https://oauth2.googleapis.com/token",
    iat: nowSec,
    exp: nowSec + 3600,
  }));
  const signingInput = `${header}.${payload}`;
  const key = await crypto.subtle.importKey(
    "pkcs8",
    pemToArrayBuffer(sa.private_key),
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["sign"],
  );
  const sig = new Uint8Array(
    await crypto.subtle.sign("RSASSA-PKCS1-v1_5", key, new TextEncoder().encode(signingInput)),
  );
  const jwt = `${signingInput}.${b64UrlEncodeBytes(sig)}`;

  const res = await fetch("https://oauth2.googleapis.com/token", {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion: jwt,
    }),
  });
  const body = await res.json();
  if (!res.ok || !body.access_token) {
    throw new Error(`Erro OAuth Firebase: ${JSON.stringify(body)}`);
  }
  cachedGoogleToken = { token: body.access_token, expMs: now + 3500_000 };
  return body.access_token;
}

// Verifica o Firebase ID Token enviado pelo app no Authorization: Bearer <token>
async function verifyFirebaseIdToken(authHeader: string | null, projectId: string): Promise<{ uid: string; email: string }> {
  if (!authHeader || !authHeader.startsWith("Bearer ")) {
    throw new Error("Token de autenticação ausente.");
  }
  const token = authHeader.slice(7).trim();
  const parts = token.split(".");
  if (parts.length !== 3) throw new Error("JWT inválido.");

  const header = JSON.parse(new TextDecoder().decode(b64UrlDecodeBytes(parts[0])));
  const payload = JSON.parse(new TextDecoder().decode(b64UrlDecodeBytes(parts[1])));
  const nowSec = Math.floor(Date.now() / 1000);
  if (payload.aud !== projectId) throw new Error("Projeto do token inválido.");
  if (payload.iss !== `https://securetoken.google.com/${projectId}`) throw new Error("Emissor inválido.");
  if (!payload.sub || typeof payload.sub !== "string") throw new Error("UID inválido.");
  if (typeof payload.exp !== "number" || payload.exp <= nowSec) throw new Error("Sessão expirada.");

  const jwkRes = await fetch(
    "https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com",
  );
  const jwkBody = await jwkRes.json();
  const jwk = (jwkBody.keys ?? []).find((k: { kid?: string }) => k.kid === header.kid);
  if (!jwk) throw new Error("Chave pública do Firebase não encontrada.");

  const cryptoKey = await crypto.subtle.importKey(
    "jwk",
    jwk,
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["verify"],
  );
  const valid = await crypto.subtle.verify(
    "RSASSA-PKCS1-v1_5",
    cryptoKey,
    b64UrlDecodeBytes(parts[2]),
    new TextEncoder().encode(`${parts[0]}.${parts[1]}`),
  );
  if (!valid) throw new Error("Assinatura do token Firebase inválida.");

  return { uid: payload.sub, email: typeof payload.email === "string" ? payload.email : "" };
}

function fsBaseUrl(projectId: string, dbId: string): string {
  return `https://firestore.googleapis.com/v1/projects/${projectId}/databases/${dbId}/documents`;
}

async function fsGetDoc(baseUrl: string, token: string, docPath: string): Promise<Record<string, any> | null> {
  const res = await fetch(`${baseUrl}/${docPath}`, {
    headers: { Authorization: `Bearer ${token}` },
  });
  if (res.status === 404) return null;
  if (!res.ok) throw new Error(`Erro Firestore GET ${docPath}: ${await res.text()}`);
  return await res.json();
}

function readIntField(doc: Record<string, any> | null, key: string, fallback: number): number {
  const v = doc?.fields?.[key]?.integerValue ?? doc?.fields?.[key]?.doubleValue;
  const n = Number(v);
  return Number.isFinite(n) ? Math.trunc(n) : fallback;
}

function readBoolField(doc: Record<string, any> | null, key: string, fallback: boolean): boolean {
  const v = doc?.fields?.[key]?.booleanValue;
  return typeof v === "boolean" ? v : fallback;
}

async function creditPaymentIfApproved(
  paymentId: string,
  mpToken: string,
  sa: ServiceAccount,
  projectId: string,
  dbId: string,
): Promise<{ paid: boolean; status: string; atualizadoNoServidor: boolean }> {
  const mpRes = await fetch(`https://api.mercadopago.com/v1/payments/${encodeURIComponent(paymentId)}`, {
    headers: { Authorization: `Bearer ${mpToken}` },
  });
  if (!mpRes.ok) {
    throw new Error(`Mercado Pago retornou ${mpRes.status} ao consultar pagamento ${paymentId}.`);
  }
  const mp = await mpRes.json();
  const status = String(mp.status ?? "pending");
  if (status !== "approved") {
    return { paid: false, status, atualizadoNoServidor: false };
  }

  const meta = mp.metadata ?? {};
  const uid = String(meta.uid ?? "").trim();
  const tipo = String(meta.tipo ?? "ativacao").trim();
  const qtdPerfis = Math.min(Math.max(Number(meta.qtd_perfis ?? 1) || 1, 1), 4);
  const incluiInfantil = Boolean(meta.inclui_infantil);
  if (!uid) {
    throw new Error("Pagamento aprovado sem uid nos metadados.");
  }

  const gToken = await getGoogleAccessToken(sa);
  const base = fsBaseUrl(projectId, dbId);
  const docPrefix = `projects/${projectId}/databases/${dbId}/documents`;

  // Verifica se já foi creditado antes (idempotência)
  const existingPay = await fsGetDoc(base, gToken, `pagamentos_pix/${paymentId}`);
  if (existingPay) {
    return { paid: true, status, atualizadoNoServidor: true };
  }

  const [userDoc, sysDoc] = await Promise.all([
    fsGetDoc(base, gToken, `users/${uid}`),
    fsGetDoc(base, gToken, "app_config/sistema_config"),
  ]);

  const diasPlano = Math.min(Math.max(readIntField(sysDoc, "diasGratisAposAtivacao", 30), 1), 365);
  const cobrancaAtiva = readBoolField(sysDoc, "cobrancaAtiva", false);
  const cobrancaAtivadaEmMs = Math.max(readIntField(sysDoc, "cobrancaAtivadaEmMs", 0), 0);
  const prevLim = Math.min(Math.max(readIntField(userDoc, "limitePerfis", 0), 0), 20);
  const prevInf = readBoolField(userDoc, "incluiInfantil", false);
  const prevAss = Math.max(readIntField(userDoc, "assinaturaAteMs", 0), 0);
  const prevManual = readBoolField(userDoc, "vencimentoManual", false);
  const nowMs = Date.now();

  const carenciaAteMs = (cobrancaAtiva && !prevManual && cobrancaAtivadaEmMs > 0)
    ? addCalendarPeriodBrtEndOfDay(cobrancaAtivadaEmMs, diasPlano)
    : 0;
  const vencAtualEfetivo = prevManual ? prevAss : Math.max(carenciaAteMs, prevAss);

  let novoLim = prevLim;
  let novoInf = prevInf;
  let novaAss = prevAss;

  if (tipo === "renovacao") {
    novoLim = Math.max(prevLim, 1);
    const baseMs = vencAtualEfetivo >= nowMs ? vencAtualEfetivo : nowMs;
    novaAss = addCalendarPeriodBrtEndOfDay(baseMs, diasPlano);
  } else {
    novoLim = Math.min(prevLim + qtdPerfis, 4);
    novoInf = prevInf || incluiInfantil;
    const baseMs = vencAtualEfetivo >= nowMs ? vencAtualEfetivo : nowMs;
    if (cobrancaAtiva || prevAss > 0) {
      novaAss = addCalendarPeriodBrtEndOfDay(baseMs, diasPlano);
    }
  }

  const nowIso = new Date(nowMs).toISOString();
  const commitRes = await fetch(
    `https://firestore.googleapis.com/v1/projects/${projectId}/databases/${dbId}/documents:commit`,
    {
      method: "POST",
      headers: {
        Authorization: `Bearer ${gToken}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({
        writes: [
          {
            currentDocument: { exists: false },
            update: {
              name: `${docPrefix}/pagamentos_pix/${paymentId}`,
              fields: {
                paymentId: { stringValue: String(paymentId) },
                uid: { stringValue: uid },
                tipo: { stringValue: tipo },
                qtdPerfis: { integerValue: String(qtdPerfis) },
                incluiInfantil: { booleanValue: incluiInfantil },
                valor: { doubleValue: Number(mp.transaction_amount ?? 0) },
                creditadoEmMs: { integerValue: String(nowMs) },
                createdAt: { timestampValue: nowIso },
              },
            },
          },
          {
            update: {
              name: `${docPrefix}/users/${uid}`,
              fields: {
                uid: { stringValue: uid },
                ativado: { booleanValue: true },
                limitePerfis: { integerValue: String(novoLim) },
                incluiInfantil: { booleanValue: novoInf },
                assinaturaAteMs: { integerValue: String(novaAss) },
                vencimentoManual: { booleanValue: false },
                updatedAt: { timestampValue: nowIso },
              },
            },
            updateMask: {
              fieldPaths: [
                "uid",
                "ativado",
                "limitePerfis",
                "incluiInfantil",
                "assinaturaAteMs",
                "vencimentoManual",
                "updatedAt",
              ],
            },
          },
        ],
      }),
    },
  );

  // ALREADY_EXISTS (409) significa que o webhook e o polling rodaram juntos e o primeiro já creditou
  if (!commitRes.ok && commitRes.status !== 409) {
    throw new Error(`Erro ao atualizar usuário no Firestore: ${await commitRes.text()}`);
  }

  return { paid: true, status, atualizadoNoServidor: true };
}

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") {
    return new Response(null, { status: 204, headers: CORS_HEADERS });
  }

  try {
    const mpToken = Deno.env.get("MERCADOPAGO_ACCESS_TOKEN")?.trim() ?? "";
    if (!mpToken) {
      return jsonResp({ error: "MERCADOPAGO_ACCESS_TOKEN não configurado." }, 500);
    }
    const sa = getServiceAccount();
    const projectId = Deno.env.get("FIREBASE_PROJECT_ID")?.trim() || sa.project_id || DEFAULT_PROJECT_ID;
    const dbId = Deno.env.get("FIREBASE_DATABASE_ID")?.trim() || DEFAULT_DATABASE_ID;

    const url = new URL(req.url);
    const body = req.method === "POST" ? await req.json().catch(() => ({})) : {};

    // 1) Webhook automático enviado pelo Mercado Pago quando o Pix é pago
    const isAppAction = body.action === "create_pix" || body.action === "check_pix";
    const webhookPaymentId =
      (!isAppAction && (body?.data?.id || url.searchParams.get("data.id") || url.searchParams.get("id"))) || null;

    if (webhookPaymentId && (body?.type === "payment" || url.searchParams.get("topic") === "payment" || url.searchParams.get("type") === "payment" || !isAppAction)) {
      const res = await creditPaymentIfApproved(String(webhookPaymentId), mpToken, sa, projectId, dbId);
      return jsonResp({ ok: true, ...res });
    }

    // 2) Chamadas autenticadas do aplicativo Android (create_pix / check_pix)
    const user = await verifyFirebaseIdToken(req.headers.get("authorization"), projectId);

    if (body.action === "create_pix") {
      const tipo = ["ativacao", "perfil_extra", "renovacao"].includes(String(body.tipo))
        ? String(body.tipo)
        : "ativacao";
      const qtdPerfis = Math.min(Math.max(Number(body.qtdPerfis ?? 1) || 1, 1), 4);
      const incluiInfantil = Boolean(body.incluiInfantil);

      // Calcula o valor oficial direto do Firestore (/app_config/sistema_config)
      const gToken = await getGoogleAccessToken(sa);
      const sysDoc = await fsGetDoc(fsBaseUrl(projectId, dbId), gToken, "app_config/sistema_config");
      const precoPerfil = Math.max(readIntField(sysDoc, "precoPerfilCentavos", 1000), 100);
      const precoRenov = Math.max(readIntField(sysDoc, "precoRenovacaoCentavos", 1500), 100);

      const valorCentavos =
        tipo === "renovacao"
          ? precoRenov + Math.max(qtdPerfis - 1, 0) * precoPerfil
          : qtdPerfis * precoPerfil;

      const valorReais = Number((valorCentavos / 100).toFixed(2));
      const notificationUrl = Deno.env.get("PIX_WEBHOOK_URL")?.trim() || DEFAULT_WEBHOOK_URL;
      const descricao = String(body.descricao ?? `MovFlix (${qtdPerfis} perfil(is))`).slice(0, 120);

      const mpRes = await fetch("https://api.mercadopago.com/v1/payments", {
        method: "POST",
        headers: {
          Authorization: `Bearer ${mpToken}`,
          "Content-Type": "application/json",
          "X-Idempotency-Key": `${user.uid}-${Date.now()}-${crypto.randomUUID()}`,
        },
        body: JSON.stringify({
          transaction_amount: valorReais,
          description: descricao,
          payment_method_id: "pix",
          notification_url: notificationUrl,
          payer: {
            email: user.email || String(body.email || "cliente@movflix.app"),
          },
          metadata: {
            uid: user.uid,
            tipo,
            qtd_perfis: qtdPerfis,
            inclui_infantil: incluiInfantil,
          },
        }),
      });

      const mpData = await mpRes.json();
      if (!mpRes.ok || !mpData.id) {
        return jsonResp({ error: mpData?.message ?? "Erro ao criar Pix no Mercado Pago." }, 502);
      }

      const txData = mpData.point_of_interaction?.transaction_data ?? {};
      return jsonResp({
        txId: String(mpData.id),
        qrCode: String(txData.qr_code ?? ""),
        qrCodeBase64: txData.qr_code_base64 ?? null,
        valorCentavos,
        expiraEmSegundos: 900,
      });
    }

    if (body.action === "check_pix") {
      const txId = String(body.txId ?? "").trim();
      if (!txId) return jsonResp({ error: "txId obrigatório." }, 400);
      const res = await creditPaymentIfApproved(txId, mpToken, sa, projectId, dbId);
      return jsonResp(res);
    }

    return jsonResp({ error: "Ação desconhecida." }, 400);
  } catch (err) {
    const message = err instanceof Error ? err.message : "Erro interno";
    return jsonResp({ error: message }, 400);
  }
});
