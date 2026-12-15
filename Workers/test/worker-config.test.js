import test from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";

const config = JSON.parse(readFileSync(new URL("../wrangler.jsonc", import.meta.url), "utf8"));

test("Cloudflare binds the dedicated four-player Trix Durable Object", () => {
  const bindings = config.durable_objects.bindings;
  assert.ok(bindings.some((binding) =>
    binding.name === "TRIX_LOBBY" && binding.class_name === "TrixLobby",
  ));
  assert.ok(bindings.some((binding) =>
    binding.name === "GAME_LOBBY" && binding.class_name === "GameLobby",
  ));
  assert.ok(bindings.some((binding) =>
    binding.name === "ACCOUNTS" && binding.class_name === "AccountStore",
  ));
});

test("Trix Lobby is registered as a SQLite Durable Object migration", () => {
  const migration = config.migrations.find((item) => item.tag === "v3");
  assert.ok(migration);
  assert.deepEqual(migration.new_sqlite_classes, ["TrixLobby"]);
});
