/** @type {import('next').NextConfig} */
const nextConfig = {
  poweredByHeader: false,
  // Self-contained server build for the Hostinger VPS Docker image (6 Dec 2026). Vercel ignores this.
  output: "standalone",
  experimental: { instrumentationHook: true },
};
module.exports = nextConfig;
