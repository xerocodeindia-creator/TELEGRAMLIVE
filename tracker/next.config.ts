import type { NextConfig } from 'next';
// Self-contained server build for the Hostinger VPS (6 Dec 2026).
const nextConfig: NextConfig = { output: 'standalone', poweredByHeader: false, outputFileTracingRoot: process.cwd() };
export default nextConfig;
