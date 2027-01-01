// Playwright Test as these tests use it: each test gets its own Kalinka server and home, the page's address is that
// server's, and a test fails when its page asks any other host.
import { test as base, expect } from "@playwright/test";
import { startKalinkaServer, type KalinkaServer } from "./kalinka-server.ts";
import { repositoryRoot } from "./product-words.ts";

interface KalinkaFixtures {
  lessonsFrom: string;
  kalinkaServer: KalinkaServer;
  onlyTheServersOwnHost: void;
}

/** The test function of these browser tests, with a fresh Kalinka server for every test. */
export const test = base.extend<KalinkaFixtures>({
  lessonsFrom: [repositoryRoot, { option: true }],
  kalinkaServer: async ({ lessonsFrom }, use) => {
    const server = await startKalinkaServer(lessonsFrom);
    try {
      await use(server);
    } finally {
      await server.stop();
    }
  },
  baseURL: async ({ kalinkaServer }, use) => {
    await use(kalinkaServer.address);
  },
  onlyTheServersOwnHost: [
    async ({ page, kalinkaServer }, use) => {
      const serverOrigin = new URL(kalinkaServer.address).origin;
      const otherHosts: string[] = [];
      page.on("request", (request) => {
        if (new URL(request.url()).origin !== serverOrigin) {
          otherHosts.push(request.url());
        }
      });
      await use();
      expect(otherHosts, `requests the page sent to a host other than ${serverOrigin}`).toEqual([]);
    },
    { auto: true },
  ],
});

export { expect };
