import type { Metadata } from "next";
import Link from "next/link";

import { AppHeading } from "@/components/app-heading";
import { RegisterForm } from "@/components/register-form";

export const metadata: Metadata = {
  title: "Create account · DocuMind",
};

export default function RegisterPage() {
  return (
    <main className="mx-auto flex w-full max-w-sm flex-1 flex-col justify-center gap-6 px-6 py-16">
      <AppHeading />
      <h2 className="text-lg font-medium">Create an account</h2>
      <RegisterForm />
      <p className="text-sm text-muted-foreground">
        Already have an account?{" "}
        <Link href="/login" className="text-foreground underline-offset-4 hover:underline">
          Sign in
        </Link>
      </p>
    </main>
  );
}
