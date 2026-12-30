import type { Metadata } from "next";
import { QueryProvider } from "@/components/QueryProvider";
import { ToastProvider } from "@/components/ToastProvider";

// @ts-ignore Next.js handles global CSS imports at build time.
import "./globals.css";

export const metadata: Metadata = {
  title: "NotifyHub Dashboard",
  description: "Monitor notifications, delivery attempts, templates, and webhooks",
};

export default function RootLayout({
  children,
}: Readonly<{
  children: React.ReactNode;
}>) {
  return (
    <html lang="en">
      <body className="antialiased">
        <QueryProvider>
          <ToastProvider>{children}</ToastProvider>
        </QueryProvider>
      </body>
    </html>
  );
}
