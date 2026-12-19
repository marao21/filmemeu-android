const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated user: cannot read or write users, perfis, or progresso", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      displayName: "Alice",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("perfis").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("progresso").get()
  );
});

test("Authenticated owner: UserAccount create, partial update, and anti-spoofing", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      displayName: "Alice",
      email: "alice@example.com",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice M.",
      updatedAt: updated,
    })
  );

  // Listing all users must always fail
  await assertFails(aliceDb.collection("users").get());

  // Cross-user read/write must fail
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      displayName: "Hacked",
      updatedAt: updated,
    })
  );

  // Shadow field or tampered uid/timestamp must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: updated,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: updated,
      updatedAt: updated,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).set({
      uid: ALICE_UID,
      createdAt: created,
      updatedAt: created,
    })
  );
});

test("Authenticated owner: Perfis create, list, update, delete, and kid-profile protection", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);

  // Empty subcollection list must succeed for owner
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("perfis").get()
  );

  // Create owner adult profile and kids profile (NO `id` field)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("perfis").doc("principal").set({
      userId: ALICE_UID,
      nome: "Alice",
      infantil: false,
      cor: "#38bdf8",
      figura: "sorriso",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("perfis").doc("infantil").set({
      userId: ALICE_UID,
      nome: "Infantil",
      infantil: true,
      cor: "#f59e0b",
      figura: "sorriso",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial update allowed on nome, cor, figura, updatedAt
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("perfis").doc("principal").update({
      nome: "Alice Silva",
      cor: "#a78bfa",
      figura: "estrela",
      updatedAt: updated,
    })
  );

  // Cannot mutate infantil flag or createdAt or inject extra id field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("perfis").doc("principal").update({
      infantil: true,
      updatedAt: updated,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("perfis").doc("extra_1").set({
      id: "extra_1",
      userId: ALICE_UID,
      nome: "Teste",
      infantil: false,
      cor: "#38bdf8",
      figura: "sorriso",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Oversized nome (> 30) must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("perfis").doc("bad_len").set({
      userId: ALICE_UID,
      nome: "A".repeat(31),
      infantil: false,
      cor: "#38bdf8",
      figura: "sorriso",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Cannot delete Infantil profile, can delete regular profile
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("perfis").doc("infantil").delete()
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("perfis").doc("principal").delete()
  );

  // Bob cannot list or read Alice's perfis
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("perfis").get()
  );
});

test("Authenticated owner: Progresso create, filtered query, partial update, and delete", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);

  const docId = "principal_serie_1399";
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("progresso").doc(docId).set({
      userId: ALICE_UID,
      perfilId: "principal",
      tmdbId: 1399,
      kind: "serie",
      titulo: "Game of Thrones",
      poster: "https://image.tmdb.org/t/p/w342/poster.jpg",
      temporada: 1,
      episodio: 2,
      segundo: 420,
      duracao: 3200,
      terminou: false,
      vistoEmMs: Date.now() - 2000,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Kotlin-aligned filtered query
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("progresso")
      .where("perfilId", "==", "principal")
      .get()
  );

  // Partial update on mutable progress fields
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("progresso").doc(docId).update({
      titulo: "Game of Thrones",
      temporada: 1,
      episodio: 3,
      segundo: 120,
      duracao: 3400,
      terminou: false,
      vistoEmMs: Date.now() - 500,
      updatedAt: updated,
    })
  );

  // Immutable field tampering or future timestamp must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("progresso").doc(docId).update({
      tmdbId: 9999,
      updatedAt: updated,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("progresso").doc("future_1").set({
      userId: ALICE_UID,
      perfilId: "principal",
      tmdbId: 550,
      kind: "filme",
      titulo: "Fight Club",
      temporada: 1,
      episodio: 1,
      segundo: 10,
      duracao: 7200,
      terminou: false,
      vistoEmMs: Date.now(),
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Bob cannot read, query, or delete Alice's progress
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("progresso")
      .where("perfilId", "==", "principal")
      .get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("progresso").doc(docId).delete()
  );

  // Alice can delete her own progress
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("progresso").doc(docId).delete()
  );
});

test("AppAtualizacao (/app_config/atualizacao): verified admin write, spoofing defense, and user read", async () => {
  const ADMIN_UID = "admin_kelly_1";
  const SPOOF_UID = "spoof_kelly_2";
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const spoofAdminDb = testEnv.authenticatedContext(SPOOF_UID, {
    email: "kellyzauso@gmail.com",
    email_verified: false,
  }).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: "kellyzauso@gmail.com",
    email_verified: true,
  }).firestore();

  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);
  const docRefAdmin = adminDb.collection("app_config").doc("atualizacao");

  // Unauthenticated CAN get /app_config/atualizacao so devices check updates before/after login,
  // CANNOT list /app_config, and CANNOT write
  await assertSucceeds(unauthDb.collection("app_config").doc("atualizacao").get());
  await assertFails(unauthDb.collection("app_config").get());
  await assertFails(
    unauthDb.collection("app_config").doc("atualizacao").set({
      versaoCodigo: 32,
      versaoNome: "4.1",
      urlApk: "https://evil.example.com/app.apk",
      obrigatoria: true,
      atualizadoPorUid: "unauth",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Spoofed unverified email matching admin cannot write
  await assertFails(
    spoofAdminDb.collection("app_config").doc("atualizacao").set({
      versaoCodigo: 32,
      versaoNome: "4.1",
      urlApk: "https://evil.example.com/app.apk",
      obrigatoria: true,
      atualizadoPorUid: SPOOF_UID,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Regular signed-in user cannot write
  await assertFails(
    aliceDb.collection("app_config").doc("atualizacao").set({
      versaoCodigo: 32,
      versaoNome: "4.1",
      urlApk: "https://example.com/movflix.apk",
      obrigatoria: false,
      atualizadoPorUid: ALICE_UID,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Verified admin creates update config (without optional notas)
  await assertSucceeds(
    docRefAdmin.set({
      versaoCodigo: 32,
      versaoNome: "4.1",
      urlApk: "https://example.com/movflix-4.1.apk",
      obrigatoria: false,
      atualizadoPorUid: ADMIN_UID,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Verified admin updates config with notes & mandatory flag
  await assertSucceeds(
    docRefAdmin.update({
      versaoCodigo: 33,
      versaoNome: "4.2",
      urlApk: "https://example.com/movflix-4.2.apk",
      notas: "Melhorias no player e legenda.",
      obrigatoria: true,
      atualizadoPorUid: ADMIN_UID,
      updatedAt: updated,
    })
  );

  // Invalid URL scheme or ghost field or createdAt tamper must fail even for admin
  await assertFails(
    docRefAdmin.update({
      urlApk: "javascript:alert(1)",
      updatedAt: updated,
    })
  );
  await assertFails(
    docRefAdmin.update({
      ghostField: "bad",
      updatedAt: updated,
    })
  );
  await assertFails(
    docRefAdmin.update({
      createdAt: updated,
      updatedAt: updated,
    })
  );

  // Admin cannot delete app_config
  await assertFails(docRefAdmin.delete());

  // Regular signed-in user CAN get app_config/atualizacao, CANNOT list app_config, CANNOT update
  await assertSucceeds(aliceDb.collection("app_config").doc("atualizacao").get());
  await assertFails(aliceDb.collection("app_config").get());
  await assertFails(
    aliceDb.collection("app_config").doc("atualizacao").update({
      versaoCodigo: 99,
      updatedAt: updated,
    })
  );
});

test("IptvConfig (/app_config/iptv_listas): admin-only add/remove, spoofing defense, and user read", async () => {
  const ADMIN_UID = "admin_kelly_1";
  const SPOOF_UID = "spoof_kelly_2";
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const spoofAdminDb = testEnv.authenticatedContext(SPOOF_UID, {
    email: "kellyzauso@gmail.com",
    email_verified: false,
  }).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: "kellyzauso@gmail.com",
    email_verified: true,
  }).firestore();

  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);
  const docRefAdmin = adminDb.collection("app_config").doc("iptv_listas");

  // Unauthenticated cannot read or write
  await assertFails(unauthDb.collection("app_config").doc("iptv_listas").get());

  // Non-admin or unverified email cannot write
  await assertFails(
    aliceDb.collection("app_config").doc("iptv_listas").set({
      custom: [{ chave: "custom_1", rotulo: "Brasil", url: "https://iptv-org.github.io/iptv/countries/br.m3u" }],
      ocultas: [],
      atualizadoPorUid: ALICE_UID,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    spoofAdminDb.collection("app_config").doc("iptv_listas").set({
      custom: [],
      ocultas: ["music"],
      atualizadoPorUid: SPOOF_UID,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Verified admin creates iptv_listas
  await assertSucceeds(
    docRefAdmin.set({
      custom: [{ chave: "custom_1", rotulo: "Brasil", url: "https://iptv-org.github.io/iptv/countries/br.m3u" }],
      ocultas: ["music"],
      atualizadoPorUid: ADMIN_UID,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Verified admin removes/updates lists
  await assertSucceeds(
    docRefAdmin.update({
      custom: [],
      ocultas: [],
      atualizadoPorUid: ADMIN_UID,
      updatedAt: updated,
    })
  );

  // Invalid URL scheme or ghost field must fail even for admin
  await assertFails(
    docRefAdmin.update({
      custom: [{ chave: "bad", rotulo: "Bad", url: "ftp://example.com/list.m3u" }],
      atualizadoPorUid: ADMIN_UID,
      updatedAt: updated,
    })
  );
  await assertFails(
    docRefAdmin.update({
      extraField: true,
      updatedAt: updated,
    })
  );

  // Regular signed-in user CAN get app_config/iptv_listas, CANNOT update or delete
  await assertSucceeds(aliceDb.collection("app_config").doc("iptv_listas").get());
  await assertFails(
    aliceDb.collection("app_config").doc("iptv_listas").update({
      ocultas: ["br"],
      atualizadoPorUid: ALICE_UID,
      updatedAt: updated,
    })
  );
  await assertFails(docRefAdmin.delete());
});

test("Authenticated owner: Favoritos (Minha Lista) create, filtered query, partial update, delete, and isolation", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);

  const favId = "principal_filme_550";
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("favoritos").get()
  );

  // Create favorite movie matching Kotlin payload
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("favoritos").doc(favId).set({
      userId: ALICE_UID,
      perfilId: "principal",
      tmdbId: 550,
      kind: "filme",
      titulo: "Clube da Luta",
      poster: "https://image.tmdb.org/t/p/w342/poster.jpg",
      ano: 1999,
      nota: 8.4,
      salvoEmMs: Date.now() - 2000,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Filtered query by perfilId (mirrors FavoritosNuvem)
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("favoritos")
      .where("perfilId", "==", "principal")
      .get()
  );

  // Partial update on mutable fields
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("favoritos").doc(favId).update({
      titulo: "Clube da Luta (HD)",
      salvoEmMs: Date.now() - 500,
      updatedAt: updated,
    })
  );

  // Ghost field, future timestamp, and immutable field tampering must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("favoritos").doc(favId).update({
      ghostField: "bad",
      updatedAt: updated,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("favoritos").doc(favId).update({
      tmdbId: 999,
      updatedAt: updated,
    })
  );

  // Cross-user access must fail
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("favoritos")
      .where("perfilId", "==", "principal")
      .get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("favoritos").doc(favId).delete()
  );

  // Owner can delete
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("favoritos").doc(favId).delete()
  );
});

test("Authenticated owner: FavoritosTv create, filtered query, update, delete, and isolation", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);

  const favTvId = "principal_abc123def456";
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("favoritos_tv").get()
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("favoritos_tv").doc(favTvId).set({
      userId: ALICE_UID,
      perfilId: "principal",
      url: "https://cdn.example.com/globo.m3u8",
      nome: "Rede Globo",
      salvoEmMs: Date.now() - 2000,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("favoritos_tv")
      .where("perfilId", "==", "principal")
      .get()
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("favoritos_tv").doc(favTvId).update({
      nome: "TV Globo",
      salvoEmMs: Date.now() - 500,
      updatedAt: updated,
    })
  );

  // Reject invalid scheme, immutable url mutation, and cross-user read
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("favoritos_tv").doc("bad_1").set({
      userId: ALICE_UID,
      perfilId: "principal",
      url: "ftp://cdn.example.com/globo.m3u8",
      salvoEmMs: Date.now(),
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("favoritos_tv").doc(favTvId).update({
      url: "https://evil.example.com/other.m3u8",
      updatedAt: updated,
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("favoritos_tv").doc(favTvId).get()
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("favoritos_tv").doc(favTvId).delete()
  );
});

test("Admin Analytics & Presence (/users): only verified admin can list/read users, spoofing fails, presence updates work", async () => {
  const ADMIN_UID = "admin_kelly_1";
  const SPOOF_UID = "spoof_kelly_2";
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, {
    email: "bob@example.com",
    email_verified: true,
  }).firestore();
  const spoofAdminDb = testEnv.authenticatedContext(SPOOF_UID, {
    email: "kellyzauso@gmail.com",
    email_verified: false,
  }).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: "kellyzauso@gmail.com",
    email_verified: true,
  }).firestore();

  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);

  // Alice writes account + presence telemetry
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      displayName: "Alice",
      email: "alice@example.com",
      online: true,
      lastSeenMs: Date.now() - 1000,
      dispositivo: "TV Box",
      modelo: "Xiaomi Mi Box",
      versaoApp: "v7.0 (70)",
      telaAtual: "TV ao Vivo",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Heartbeat update by owner
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      online: false,
      lastSeenMs: Date.now(),
      telaAtual: "Catálogo",
      updatedAt: updated,
    })
  );

  // Unauthenticated, regular users, and unverified spoof admin CANNOT list /users
  await assertFails(unauthDb.collection("users").get());
  await assertFails(aliceDb.collection("users").get());
  await assertFails(bobDb.collection("users").get());
  await assertFails(spoofAdminDb.collection("users").get());
  await assertFails(spoofAdminDb.collection("users").doc(ALICE_UID).get());

  // Verified admin CAN list /users and inspect presence/device counts
  await assertSucceeds(adminDb.collection("users").get());
  await assertSucceeds(adminDb.collection("users").doc(ALICE_UID).get());

  // Admin cannot tamper with Alice's user doc
  await assertFails(
    adminDb.collection("users").doc(ALICE_UID).update({
      online: true,
      updatedAt: updated,
    })
  );
});

test("Admin Ads & System Config (/app_config/sistema_anuncio & sistema_config): admin-only write, spoofing defense, and user read", async () => {
  const ADMIN_UID = "admin_kelly_1";
  const SPOOF_UID = "spoof_kelly_2";
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const spoofAdminDb = testEnv.authenticatedContext(SPOOF_UID, {
    email: "kellyzauso@gmail.com",
    email_verified: false,
  }).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: "kellyzauso@gmail.com",
    email_verified: true,
  }).firestore();

  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);
  const adsRef = adminDb.collection("app_config").doc("sistema_anuncio");
  const sysRef = adminDb.collection("app_config").doc("sistema_config");

  // Unauthenticated cannot read or write
  await assertFails(unauthDb.collection("app_config").doc("sistema_anuncio").get());
  await assertFails(unauthDb.collection("app_config").doc("sistema_config").get());

  // Regular user & unverified spoof admin cannot write ads or system config
  await assertFails(
    aliceDb.collection("app_config").doc("sistema_anuncio").set({
      anuncios: [],
      atualizadoPorUid: ALICE_UID,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    spoofAdminDb.collection("app_config").doc("sistema_config").set({
      manutencaoAtiva: true,
      manutencaoMensagem: "Hack",
      tvAoVivoAtiva: false,
      atualizadoPorUid: SPOOF_UID,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Verified admin creates and updates system ads
  await assertSucceeds(
    adsRef.set({
      anuncios: [
        {
          id: "ad_1",
          ativo: true,
          tipo: "banner",
          titulo: "Novidade MovFlix",
          mensagem: "Confira os novos canais em HD na aba TV.",
          imagemUrl: "https://example.com/banner.jpg",
          botaoTexto: "Ver agora",
          linkUrl: "https://example.com/promo",
          destino: "todos",
          criadoEmMs: Date.now() - 2000,
        },
      ],
      atualizadoPorUid: ADMIN_UID,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    adsRef.update({
      anuncios: [],
      atualizadoPorUid: ADMIN_UID,
      updatedAt: updated,
    })
  );

  // Invalid ad URL scheme (javascript:) or unknown tipo or bad videoUrl must fail even for admin
  await assertFails(
    adsRef.update({
      anuncios: [
        {
          id: "ad_bad",
          ativo: true,
          tipo: "banner",
          titulo: "XSS",
          mensagem: "Bad link",
          linkUrl: "javascript:alert(1)",
          destino: "todos",
        },
      ],
      atualizadoPorUid: ADMIN_UID,
      updatedAt: updated,
    })
  );
  await assertFails(
    adsRef.update({
      anuncios: [
        {
          id: "ad_bad_video",
          ativo: true,
          tipo: "player_video",
          titulo: "Video ruim",
          mensagem: "Sem scheme http",
          videoUrl: "file:///sdcard/ad.mp4",
          destino: "todos",
          intervaloSegundos: 300,
          pularAposSegundos: 5,
        },
      ],
      atualizadoPorUid: ADMIN_UID,
      updatedAt: updated,
    })
  );
  await assertFails(
    adsRef.update({
      anuncios: [
        {
          id: "ad_bad_skip",
          ativo: true,
          tipo: "player_video",
          titulo: "Skip inválido",
          mensagem: "Acima do limite",
          videoUrl: "https://cdn.example.com/ad.mp4",
          destino: "todos",
          intervaloSegundos: 0,
          pularAposSegundos: 500,
        },
      ],
      atualizadoPorUid: ADMIN_UID,
      updatedAt: updated,
    })
  );

  // Verified admin creates player_video (YouTube-style) & tv_pausa (Netflix pause ad) and stores >12 ads (up to 50)
  const bulkAds = [
    {
      id: "ad_tv_pause_1",
      ativo: true,
      tipo: "tv_pausa",
      titulo: "Pausa patrocinada",
      mensagem: "Aproveite a pausa para conhecer nossa oferta.",
      imagemUrl: "https://cdn.example.com/pause-ad.jpg",
      botaoTexto: "Saiba mais",
      linkUrl: "https://example.com/pause",
      destino: "tv",
      criadoEmMs: Date.now() - 1500,
    },
  ];
  for (let i = 0; i < 19; i++) {
    bulkAds.push({
      id: `ad_video_${i}`,
      ativo: true,
      tipo: "player_video",
      titulo: `Patrocinador ${i + 1}`,
      mensagem: "Assista à oferta especial.",
      videoUrl: "https://cdn.example.com/promo.mp4",
      botaoTexto: "Visitar site",
      linkUrl: "https://example.com/oferta",
      destino: "todos",
      intervaloSegundos: i === 0 ? 0 : 900,
      intervaloAleatorio: i > 0,
      pularAposSegundos: 5,
      criadoEmMs: Date.now() - 1000,
    });
  }
  await assertSucceeds(
    adsRef.update({
      anuncios: bulkAds,
      atualizadoPorUid: ADMIN_UID,
      updatedAt: updated,
    })
  );

  // Exceeding max 50 ads must fail
  const tooManyAds = Array.from({ length: 51 }, (_, i) => ({
    id: `ad_extra_${i}`,
    ativo: true,
    tipo: "banner",
    titulo: `Ad ${i}`,
    mensagem: "Msg",
    destino: "todos",
  }));
  await assertFails(
    adsRef.update({
      anuncios: tooManyAds,
      atualizadoPorUid: ADMIN_UID,
      updatedAt: updated,
    })
  );

  // Verified admin creates and updates sistema_config
  await assertSucceeds(
    sysRef.set({
      manutencaoAtiva: false,
      manutencaoMensagem: "",
      tvAoVivoAtiva: true,
      atualizadoPorUid: ADMIN_UID,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    sysRef.update({
      manutencaoAtiva: true,
      manutencaoMensagem: "Sistema em manutenção rápida.",
      tvAoVivoAtiva: false,
      atualizadoPorUid: ADMIN_UID,
      updatedAt: updated,
    })
  );

  // Signed-in user can read ads and system config, cannot write or delete
  await assertSucceeds(aliceDb.collection("app_config").doc("sistema_anuncio").get());
  await assertSucceeds(aliceDb.collection("app_config").doc("sistema_config").get());
  await assertFails(adsRef.delete());
  await assertFails(sysRef.delete());

  // Admin can update billing toggle, prices, and Pix gateway config in sistema_config
  await assertSucceeds(
    sysRef.update({
      cobrancaAtiva: true,
      cobrancaAtivadaEmMs: Date.now() - 1000,
      diasGratisAposAtivacao: 30,
      precoPerfilCentavos: 1000,
      precoRenovacaoCentavos: 1500,
      chavePixManual: "pix@movflix.com",
      pixApiUrl: "https://example.supabase.co/functions/v1/pix",
      atualizadoPorUid: ADMIN_UID,
      updatedAt: updated,
    })
  );

  // Invalid pixApiUrl scheme must fail even for admin
  await assertFails(
    sysRef.update({
      pixApiUrl: "ftp://bad-url.com",
      atualizadoPorUid: ADMIN_UID,
      updatedAt: updated,
    })
  );
});

test("Activation codes (/codigos_ativacao): admin batch generation, atomic single-use claim, stacking, and anti-spoofing", async () => {
  const ADMIN_UID = "admin_kelly_1";
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, {
    email: "bob@example.com",
    email_verified: true,
  }).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: "kellyzauso@gmail.com",
    email_verified: true,
  }).firestore();

  const created = new Date(Date.now() - 15000);
  const updated = new Date(Date.now() - 1000);

  // Create Alice & Bob user docs (must NOT allow self-activation on create)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      ativado: true,
      limitePerfis: 5,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      email: "alice@example.com",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    bobDb.collection("users").doc(BOB_UID).set({
      uid: BOB_UID,
      email: "bob@example.com",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Owner cannot self-activate or inflate limitePerfis directly
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      ativado: true,
      limitePerfis: 3,
      updatedAt: updated,
    })
  );

  // Non-admin cannot create or list activation codes
  await assertFails(aliceDb.collection("codigos_ativacao").get());
  await assertFails(unauthDb.collection("codigos_ativacao").doc("MVF-1111").get());
  await assertFails(
    aliceDb.collection("codigos_ativacao").doc("MVF-FAKE").set({
      codigo: "MVF-FAKE",
      qtdPerfis: 3,
      incluiInfantil: true,
      diasExtra: 0,
      usado: false,
      criadoPorUid: ALICE_UID,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Admin creates two single-use activation codes (no expiry)
  await assertSucceeds(
    adminDb.collection("codigos_ativacao").doc("MVF-AAA1").set({
      codigo: "MVF-AAA1",
      qtdPerfis: 1,
      incluiInfantil: true,
      diasExtra: 0,
      usado: false,
      criadoPorUid: ADMIN_UID,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    adminDb.collection("codigos_ativacao").doc("MVF-BBB2").set({
      codigo: "MVF-BBB2",
      qtdPerfis: 2,
      incluiInfantil: false,
      diasExtra: 30,
      usado: false,
      criadoPorUid: ADMIN_UID,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Admin can list all codes
  await assertSucceeds(adminDb.collection("codigos_ativacao").get());

  // User cannot mark code used alone without atomically updating /users/{uid}
  await assertFails(
    aliceDb.collection("codigos_ativacao").doc("MVF-AAA1").update({
      usado: true,
      usadoPorUid: ALICE_UID,
      usadoEmMs: Date.now() - 1000,
      updatedAt: updated,
    })
  );

  // Atomic batch: Alice redeems MVF-AAA1 (1 adult profile + Kids)
  const batch1 = aliceDb.batch();
  batch1.update(aliceDb.collection("codigos_ativacao").doc("MVF-AAA1"), {
    usado: true,
    usadoPorUid: ALICE_UID,
    usadoPorEmailMascarado: "al***@example.com",
    usadoEmMs: Date.now() - 1000,
    updatedAt: updated,
  });
  batch1.update(aliceDb.collection("users").doc(ALICE_UID), {
    ativado: true,
    limitePerfis: 1,
    incluiInfantil: true,
    assinaturaAteMs: 0,
    ultimoCodigoUsado: "MVF-AAA1",
    updatedAt: updated,
  });
  await assertSucceeds(batch1.commit());

  // Cheating profile count in atomic batch must fail
  const batchCheat = aliceDb.batch();
  batchCheat.update(aliceDb.collection("codigos_ativacao").doc("MVF-BBB2"), {
    usado: true,
    usadoPorUid: ALICE_UID,
    usadoEmMs: Date.now() - 1000,
    updatedAt: updated,
  });
  batchCheat.update(aliceDb.collection("users").doc(ALICE_UID), {
    ativado: true,
    limitePerfis: 10, // MVF-BBB2 only grants +2 (1 + 2 = 3, NOT 10)
    incluiInfantil: true,
    assinaturaAteMs: Date.now() + 30 * 86400000,
    ultimoCodigoUsado: "MVF-BBB2",
    updatedAt: updated,
  });
  await assertFails(batchCheat.commit());

  // Bob CANNOT reuse MVF-AAA1 that Alice already redeemed
  const batchBobReuse = bobDb.batch();
  batchBobReuse.update(bobDb.collection("codigos_ativacao").doc("MVF-AAA1"), {
    usado: true,
    usadoPorUid: BOB_UID,
    usadoEmMs: Date.now() - 1000,
    updatedAt: updated,
  });
  batchBobReuse.update(bobDb.collection("users").doc(BOB_UID), {
    ativado: true,
    limitePerfis: 1,
    incluiInfantil: true,
    assinaturaAteMs: 0,
    ultimoCodigoUsado: "MVF-AAA1",
    updatedAt: updated,
  });
  await assertFails(batchBobReuse.commit());

  // Alice redeems MVF-BBB2 to stack +2 profiles (= 3) and +30 days
  const batch2 = aliceDb.batch();
  batch2.update(aliceDb.collection("codigos_ativacao").doc("MVF-BBB2"), {
    usado: true,
    usadoPorUid: ALICE_UID,
    usadoPorEmailMascarado: "al***@example.com",
    usadoEmMs: Date.now() - 1000,
    updatedAt: updated,
  });
  batch2.update(aliceDb.collection("users").doc(ALICE_UID), {
    ativado: true,
    limitePerfis: 3,
    incluiInfantil: true,
    assinaturaAteMs: Date.now() + 30 * 86400000,
    ultimoCodigoUsado: "MVF-BBB2",
    updatedAt: updated,
  });
  await assertSucceeds(batch2.commit());

  // Admin creates a pure-renewal code (0 extra profiles, +30 days)
  await assertSucceeds(
    adminDb.collection("codigos_ativacao").doc("MVF-REN1").set({
      codigo: "MVF-REN1",
      qtdPerfis: 0,
      incluiInfantil: false,
      diasExtra: 30,
      usado: false,
      criadoPorUid: ADMIN_UID,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Unactivated Bob CANNOT use a pure-renewal code as his first activation
  const batchBobRenewalOnly = bobDb.batch();
  batchBobRenewalOnly.update(bobDb.collection("codigos_ativacao").doc("MVF-REN1"), {
    usado: true,
    usadoPorUid: BOB_UID,
    usadoEmMs: Date.now() - 1000,
    updatedAt: updated,
  });
  batchBobRenewalOnly.update(bobDb.collection("users").doc(BOB_UID), {
    ativado: true,
    limitePerfis: 0,
    incluiInfantil: false,
    assinaturaAteMs: Date.now() + 30 * 86400000,
    ultimoCodigoUsado: "MVF-REN1",
    updatedAt: updated,
  });
  await assertFails(batchBobRenewalOnly.commit());

  // Already-activated Alice CAN redeem MVF-REN1 without changing her 3-profile limit
  const batchAliceRenew = aliceDb.batch();
  batchAliceRenew.update(aliceDb.collection("codigos_ativacao").doc("MVF-REN1"), {
    usado: true,
    usadoPorUid: ALICE_UID,
    usadoEmMs: Date.now() - 1000,
    updatedAt: updated,
  });
  batchAliceRenew.update(aliceDb.collection("users").doc(ALICE_UID), {
    ativado: true,
    limitePerfis: 3,
    incluiInfantil: true,
    assinaturaAteMs: Date.now() + 60 * 86400000,
    ultimoCodigoUsado: "MVF-REN1",
    updatedAt: updated,
  });
  await assertSucceeds(batchAliceRenew.commit());

  // Admin configures active billing with 3 days left in grace period; Bob (with assinaturaAteMs=0) activates 0d code and renews early preserving base due day
  const diaGratisInicio = Date.now() - 27 * 86400000;
  await assertSucceeds(
    adminDb.collection("app_config").doc("sistema_config").set({
      manutencaoAtiva: false,
      manutencaoMensagem: "",
      tvAoVivoAtiva: true,
      cobrancaAtiva: true,
      cobrancaAtivadaEmMs: diaGratisInicio,
      diasGratisAposAtivacao: 30,
      atualizadoPorUid: ADMIN_UID,
      createdAt: created,
      updatedAt: updated,
    })
  );
  await assertSucceeds(
    adminDb.collection("codigos_ativacao").doc("MVF-BOB0").set({
      codigo: "MVF-BOB0",
      qtdPerfis: 1,
      incluiInfantil: false,
      diasExtra: 0,
      usado: false,
      criadoPorUid: ADMIN_UID,
      createdAt: created,
      updatedAt: created,
    })
  );
  const batchBob0 = bobDb.batch();
  batchBob0.update(bobDb.collection("codigos_ativacao").doc("MVF-BOB0"), {
    usado: true,
    usadoPorUid: BOB_UID,
    usadoEmMs: Date.now() - 1000,
    updatedAt: updated,
  });
  batchBob0.update(bobDb.collection("users").doc(BOB_UID), {
    ativado: true,
    limitePerfis: 1,
    incluiInfantil: false,
    assinaturaAteMs: 0,
    ultimoCodigoUsado: "MVF-BOB0",
    updatedAt: updated,
  });
  await assertSucceeds(batchBob0.commit());

  await assertSucceeds(
    adminDb.collection("codigos_ativacao").doc("MVF-RENCAL").set({
      codigo: "MVF-RENCAL",
      qtdPerfis: 0,
      incluiInfantil: false,
      diasExtra: 30,
      usado: false,
      criadoPorUid: ADMIN_UID,
      createdAt: created,
      updatedAt: created,
    })
  );
  const batchBobGraceRenew = bobDb.batch();
  batchBobGraceRenew.update(bobDb.collection("codigos_ativacao").doc("MVF-RENCAL"), {
    usado: true,
    usadoPorUid: BOB_UID,
    usadoEmMs: Date.now() - 1000,
    updatedAt: updated,
  });
  batchBobGraceRenew.update(bobDb.collection("users").doc(BOB_UID), {
    ativado: true,
    limitePerfis: 1,
    incluiInfantil: false,
    assinaturaAteMs: Date.now() + 34 * 86400000,
    ultimoCodigoUsado: "MVF-RENCAL",
    updatedAt: updated,
  });
  await assertSucceeds(batchBobGraceRenew.commit());

  // Admin can directly grant extra profile/days on Alice's doc, and delete unused codes
  await assertSucceeds(
    adminDb.collection("users").doc(ALICE_UID).update({
      limitePerfis: 4,
      updatedAt: updated,
    })
  );
  await assertSucceeds(
    adminDb.collection("codigos_ativacao").doc("MVF-TEMP").set({
      codigo: "MVF-TEMP",
      qtdPerfis: 1,
      incluiInfantil: false,
      diasExtra: 0,
      usado: false,
      criadoPorUid: ADMIN_UID,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(adminDb.collection("codigos_ativacao").doc("MVF-TEMP").delete());
});

test("Device Lock (/dispositivos) & Simultaneous Player Sessions (sessoes_player): anti-hijack, admin unlink, and owner-only leases", async () => {
  const ADMIN_UID = "admin_kelly_1";
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, {
    email: "bob@example.com",
    email_verified: true,
  }).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: "kellyzauso@gmail.com",
    email_verified: true,
  }).firestore();

  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);
  const devHash = "a1b2c3d4e5f60718293a4b5c6d7e8f90";

  // Alice creates her user doc and binds this hardware device to her account
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      email: "alice@example.com",
      aparelhoHash: devHash,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    aliceDb.collection("dispositivos").doc(devHash).set({
      deviceHash: devHash,
      userId: ALICE_UID,
      emailMascarado: "al***@example.com",
      modelo: "Samsung S24",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Regular users cannot list all devices
  await assertFails(aliceDb.collection("dispositivos").get());

  // Bob can check the device lock (single doc get) and sees Alice owns it, CANNOT overwrite or delete it
  await assertSucceeds(bobDb.collection("dispositivos").doc(devHash).get());
  await assertFails(
    bobDb.collection("dispositivos").doc(devHash).set({
      deviceHash: devHash,
      userId: BOB_UID,
      emailMascarado: "bo***@example.com",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    bobDb.collection("dispositivos").doc(devHash).update({
      emailMascarado: "bo***@example.com",
      updatedAt: updated,
    })
  );
  await assertFails(bobDb.collection("dispositivos").doc(devHash).delete());

  // Admin CAN list/query dispositivos and unlink (delete lock + clear user aparelhoHash)
  await assertSucceeds(adminDb.collection("dispositivos").get());
  await assertSucceeds(
    adminDb.collection("dispositivos").where("userId", "==", ALICE_UID).get()
  );
  await assertSucceeds(adminDb.collection("dispositivos").doc(devHash).delete());
  await assertSucceeds(
    adminDb.collection("users").doc(ALICE_UID).update({
      aparelhoHash: "",
      updatedAt: updated,
    })
  );

  // Simultaneous player sessions (owner-only CRUD)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("sessoes_player").doc(devHash).set({
      userId: ALICE_UID,
      deviceId: devHash,
      perfilId: "principal",
      titulo: "Filme Teste",
      ativoEmMs: Date.now() - 1000,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("sessoes_player").get()
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("sessoes_player").doc(devHash).update({
      ativoEmMs: Date.now(),
      updatedAt: updated,
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("sessoes_player").get()
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("sessoes_player").doc(devHash).delete()
  );
});

test("Admin manual user lifecycle: list/delete profiles (including Infantil), manual expiry/suspend, and delete user account", async () => {
  const ADMIN_UID = "admin_kelly_1";
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, {
    email: "bob@example.com",
    email_verified: true,
  }).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: "kellyzauso@gmail.com",
    email_verified: true,
  }).firestore();

  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      email: "alice@example.com",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("perfis").doc("principal").set({
      userId: ALICE_UID,
      nome: "Alice",
      infantil: false,
      cor: "#38bdf8",
      figura: "sorriso",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("perfis").doc("infantil").set({
      userId: ALICE_UID,
      nome: "Infantil",
      infantil: true,
      cor: "#f59e0b",
      figura: "sorriso",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Non-admin Bob cannot list/delete Alice's profiles or delete Alice's account
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("perfis").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("perfis").doc("principal").delete());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).delete());

  // Admin can adjust vencimentoManual, suspend account, list & delete any profile (including Infantil), and delete the user doc
  await assertSucceeds(
    adminDb.collection("users").doc(ALICE_UID).update({
      ativado: true,
      limitePerfis: 2,
      incluiInfantil: true,
      assinaturaAteMs: Date.now() - 86400000,
      vencimentoManual: true,
      updatedAt: updated,
    })
  );
  await assertSucceeds(
    adminDb.collection("users").doc(ALICE_UID).update({
      ativado: false,
      limitePerfis: 0,
      incluiInfantil: false,
      assinaturaAteMs: 0,
      vencimentoManual: false,
      updatedAt: updated,
    })
  );

  await assertSucceeds(adminDb.collection("users").doc(ALICE_UID).collection("perfis").get());
  await assertSucceeds(adminDb.collection("users").doc(ALICE_UID).collection("perfis").doc("infantil").delete());
  await assertSucceeds(adminDb.collection("users").doc(ALICE_UID).collection("perfis").doc("principal").delete());
  await assertSucceeds(adminDb.collection("users").doc(ALICE_UID).delete());
});
