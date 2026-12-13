import type { Metadata } from "next";
import Link from "next/link";

import { AppHeading } from "@/components/app-heading";
import { LoginForm } from "@/components/login-form";

export const metadata: Metadata = {
  title: "Sign in · DocuMind",
};

export default function LoginPage() {
  return (
    <main className="mx-auto flex w-full max-w-sm flex-1 flex-col justify-center gap-6 px-6 py-16">
      <AppHeading />
      <h2 className="text-lg font-medium">Sign in</h2>
      <LoginForm />
      <p className="text-sm text-muted-foreground">
        No account yet?{" "}
        <Link href="/register" className="text-foreground underline-offset-4 hover:underline">
          Create one
        </Link>
      </p>
    </main>
  );
}
