import type { NextConfig } from "next";

const nextConfig: NextConfig = {
  // Self-contained server bundle: small production image, fast cold start.
  output: "standalone",
  compress: true,
  poweredByHeader: false,
  images: {
    formats: ["image/avif", "image/webp"],
    minimumCacheTTL: 60 * 60 * 24 * 30,
  },
  experimental: {
    // Import only the icons / charts actually used instead of whole packages.
    optimizePackageImports: ["lucide-react", "recharts", "date-fns"],
  },
};

export default nextConfig;
