import Link from "next/link";

import { AppHeading } from "@/components/app-heading";
import { apiBaseUrl } from "@/lib/api-base";

export default function Home() {
  return (
    <main className="mx-auto flex w-full max-w-2xl flex-1 flex-col justify-center gap-4 px-6 py-16">
      <AppHeading />
      <p className="text-muted-foreground">
        Sign in to upload a PDF, text, or Markdown file. Cited answers are not in
        this phase yet. The browser calls the API at {apiBaseUrl}.
      </p>
      <p className="flex gap-4 text-sm">
        <Link href="/login" className="underline-offset-4 hover:underline">
          Sign in
        </Link>
        <Link href="/register" className="underline-offset-4 hover:underline">
          Create an account
        </Link>
      </p>
    </main>
  );
}
