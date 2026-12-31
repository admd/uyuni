/*
 * SPDX-FileCopyrightText: 2026 SUSE LLC
 *
 * SPDX-License-Identifier: GPL-2.0-only
 */

import { deriveTagPattern, validateKeepPreviousCount } from "./container-image-form";

// The expectations mirror ContainerRegistryImage.tagPatternFor in java/core.
describe("deriveTagPattern", () => {
  test("selects the series of a dotted numeric tag", () => {
    expect(deriveTagPattern("5.2.2")).toBe("^5\\.2\\.\\d+(-\\d+)?$");
  });

  test("keeps a build suffix in the same series", () => {
    expect(deriveTagPattern("3.0-30.15")).toBe("^3\\.0-30\\.\\d+(-\\d+)?$");
  });

  test("returns nothing for a tag without a dotted number", () => {
    expect(deriveTagPattern("latest")).toBe("");
    expect(deriveTagPattern("5")).toBe("");
    expect(deriveTagPattern("")).toBe("");
  });

  test("escapes regex metacharacters in the series", () => {
    expect(deriveTagPattern("a+b(c).1")).toBe("^a\\+b\\(c\\)\\.\\d+(-\\d+)?$");
  });

  test("matches later releases of the series only", () => {
    const pattern = new RegExp(deriveTagPattern("5.2.2"));
    expect(pattern.test("5.2.10")).toBe(true);
    expect(pattern.test("5.2.3-1")).toBe(true);
    expect(pattern.test("5.3.0")).toBe(false);
    expect(pattern.test("5x2.3")).toBe(false);
  });
});

describe("validateKeepPreviousCount", () => {
  test("accepts empty and whole numbers", () => {
    expect(validateKeepPreviousCount(undefined)).toBeUndefined();
    expect(validateKeepPreviousCount("")).toBeUndefined();
    expect(validateKeepPreviousCount("0")).toBeUndefined();
    expect(validateKeepPreviousCount("12")).toBeUndefined();
  });

  test.each(["-1", "1.5", "1e3", "abc"])("rejects %s", (value) => {
    expect(validateKeepPreviousCount(value)).toBeTruthy();
  });
});
