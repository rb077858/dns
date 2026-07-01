import { before, after, test } from "node:test";
import { readFileSync } from "node:fs";
import {
  initializeTestEnvironment,
  assertSucceeds,
  assertFails,
} from "@firebase/rules-unit-testing";

let testEnv;

before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId: "dns-app-rules-test",
    firestore: {
      rules: readFileSync(new URL("../firestore.rules", import.meta.url), "utf8"),
    },
  });
});

after(async () => {
  await testEnv.cleanup();
});

test("admin can write a dnsServers doc", async () => {
  const admin = testEnv.authenticatedContext("admin-uid", {
    email: "rb077858@gmail.com",
    email_verified: true,
  });
  await assertSucceeds(admin.firestore().collection("dnsServers").doc("s1").set({ name: "test" }));
});

test("non-admin cannot write a dnsServers doc", async () => {
  const user = testEnv.authenticatedContext("user-uid", {
    email: "someone@gmail.com",
    email_verified: true,
  });
  await assertFails(user.firestore().collection("dnsServers").doc("s1").set({ name: "test" }));
});

test("enabled allowed user can read dnsServers", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("allowedUsers").doc("someone@gmail.com").set({
      email: "someone@gmail.com",
      enabled: true,
    });
    await ctx.firestore().collection("dnsServers").doc("s1").set({ name: "test" });
  });
  const user = testEnv.authenticatedContext("user-uid", {
    email: "someone@gmail.com",
    email_verified: true,
  });
  await assertSucceeds(user.firestore().collection("dnsServers").doc("s1").get());
});

test("disabled allowed user cannot read dnsServers", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("allowedUsers").doc("disabled@gmail.com").set({
      email: "disabled@gmail.com",
      enabled: false,
    });
    await ctx.firestore().collection("dnsServers").doc("s1").set({ name: "test" });
  });
  const user = testEnv.authenticatedContext("user-uid", {
    email: "disabled@gmail.com",
    email_verified: true,
  });
  await assertFails(user.firestore().collection("dnsServers").doc("s1").get());
});

test("unauthenticated read is denied", async () => {
  const anon = testEnv.unauthenticatedContext();
  await assertFails(anon.firestore().collection("dnsServers").doc("s1").get());
});

test("a user can read their own allowedUsers doc but not someone else's", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("allowedUsers").doc("someone@gmail.com").set({
      email: "someone@gmail.com",
      enabled: true,
    });
    await ctx.firestore().collection("allowedUsers").doc("other@gmail.com").set({
      email: "other@gmail.com",
      enabled: true,
    });
  });
  const user = testEnv.authenticatedContext("user-uid", {
    email: "someone@gmail.com",
    email_verified: true,
  });
  await assertSucceeds(user.firestore().collection("allowedUsers").doc("someone@gmail.com").get());
  await assertFails(user.firestore().collection("allowedUsers").doc("other@gmail.com").get());
});

test("non-admin cannot write allowedUsers", async () => {
  const user = testEnv.authenticatedContext("user-uid", {
    email: "someone@gmail.com",
    email_verified: true,
  });
  await assertFails(user.firestore().collection("allowedUsers").doc("someone@gmail.com").set({ enabled: true }));
});

test("the private/secrets subcollection is inaccessible to allowed users", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("allowedUsers").doc("someone@gmail.com").set({
      email: "someone@gmail.com",
      enabled: true,
    });
    await ctx
      .firestore()
      .collection("dnsServers")
      .doc("s1")
      .collection("private")
      .doc("secrets")
      .set({ nextDnsApiKey: "abc" });
  });
  const user = testEnv.authenticatedContext("user-uid", {
    email: "someone@gmail.com",
    email_verified: true,
  });
  await assertFails(
    user.firestore().collection("dnsServers").doc("s1").collection("private").doc("secrets").get()
  );
});
