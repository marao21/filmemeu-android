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

  // Unauthenticated cannot read or write app_config
  await assertFails(unauthDb.collection("app_config").doc("atualizacao").get());
  await assertFails(unauthDb.collection("app_config").get());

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

