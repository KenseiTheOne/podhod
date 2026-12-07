import { readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";
import {
  assertFails,
  assertSucceeds,
  initializeTestEnvironment,
} from "@firebase/rules-unit-testing";
import { deleteDoc, doc, getDoc, setDoc, setLogLevel, updateDoc } from "firebase/firestore";

// Denied writes are expected here; keep the SDK from logging each PERMISSION_DENIED.
setLogLevel("silent");

const PROJECT_ID = "demo-podhod";
const RULES_PATH = fileURLToPath(new URL("../../firestore.rules", import.meta.url));

// Documents under alice's tree, one per collection the app uses.
const ALICE_DOCS = [
  "users/alice/programs/p1",
  "users/alice/sessions/s1",
  "users/alice/meta/settings",
];

let testEnv;

function emulatorHostPort() {
  // emulators:exec sets FIRESTORE_EMULATOR_HOST; fall back to the port in firebase.json.
  const [host, port] = (process.env.FIRESTORE_EMULATOR_HOST ?? "127.0.0.1:8080").split(":");
  return { host, port: Number(port) };
}

before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: { rules: readFileSync(RULES_PATH, "utf8"), ...emulatorHostPort() },
  });
});

afterEach(async () => {
  await testEnv.clearFirestore();
});

after(async () => {
  await testEnv?.cleanup();
});

async function seed(path, data = { seeded: true }) {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await setDoc(doc(ctx.firestore(), path), data);
  });
}

describe("owner (alice)", () => {
  for (const path of ALICE_DOCS) {
    it(`can create, read, update and delete ${path}`, async () => {
      const db = testEnv.authenticatedContext("alice").firestore();
      const ref = doc(db, path);
      await assertSucceeds(setDoc(ref, { name: "x" }));
      await assertSucceeds(getDoc(ref));
      await assertSucceeds(updateDoc(ref, { name: "y" }));
      await assertSucceeds(deleteDoc(ref));
    });
  }
});

describe("another user (bob)", () => {
  for (const path of ALICE_DOCS) {
    it(`cannot read ${path}`, async () => {
      await seed(path);
      const db = testEnv.authenticatedContext("bob").firestore();
      await assertFails(getDoc(doc(db, path)));
    });

    it(`cannot create, update or delete ${path}`, async () => {
      const db = testEnv.authenticatedContext("bob").firestore();
      await assertFails(setDoc(doc(db, path), { name: "x" }));
      await seed(path);
      await assertFails(updateDoc(doc(db, path), { name: "y" }));
      await assertFails(deleteDoc(doc(db, path)));
    });
  }
});

describe("unauthenticated", () => {
  for (const path of ALICE_DOCS) {
    it(`cannot read ${path}`, async () => {
      await seed(path);
      const db = testEnv.unauthenticatedContext().firestore();
      await assertFails(getDoc(doc(db, path)));
    });

    it(`cannot create, update or delete ${path}`, async () => {
      const db = testEnv.unauthenticatedContext().firestore();
      await assertFails(setDoc(doc(db, path), { name: "x" }));
      await seed(path);
      await assertFails(updateDoc(doc(db, path), { name: "y" }));
      await assertFails(deleteDoc(doc(db, path)));
    });
  }
});

describe("outside users/{uid}", () => {
  it("an authenticated user cannot write a top-level collection", async () => {
    const db = testEnv.authenticatedContext("alice").firestore();
    await assertFails(setDoc(doc(db, "public/x"), { name: "x" }));
  });

  it("an authenticated user cannot read a top-level collection", async () => {
    await seed("public/x");
    const db = testEnv.authenticatedContext("alice").firestore();
    await assertFails(getDoc(doc(db, "public/x")));
  });

  it("an authenticated user cannot write the users/{uid} document of someone else", async () => {
    const db = testEnv.authenticatedContext("alice").firestore();
    await assertFails(setDoc(doc(db, "users/bob"), { name: "x" }));
  });
});
