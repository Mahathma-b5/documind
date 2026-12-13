"use client";

import { useEffect, useState } from "react";
import { useRouter } from "next/navigation";

import { AppHeading } from "@/components/app-heading";
import { Button } from "@/components/ui/button";
import { api, ApiClientError, type User } from "@/lib/api";

export default function DocumentsPage() {
  const router = useRouter();
  const [email, setEmail] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [pending, setPending] = useState(false);

  useEffect(() => {
    let cancelled = false;
    api<User>("/api/auth/me")
      .then((user) => {
        if (!cancelled) {
          setEmail(user.email);
        }
      })
      .catch((caught: unknown) => {
        if (cancelled) {
          return;
        }
        if (caught instanceof ApiClientError && caught.status === 401) {
          router.replace("/login");
          return;
        }
        setError(caught instanceof Error ? caught.message : "Could not load your account.");
      });
    return () => {
      cancelled = true;
    };
  }, [router]);

  async function logout() {
    setPending(true);
    try {
      await api("/api/auth/logout", { method: "POST" });
      router.push("/login");
      router.refresh();
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Could not log out.");
      setPending(false);
    }
  }

  return (
    <main className="mx-auto flex w-full max-w-2xl flex-1 flex-col gap-6 px-6 py-16">
      <AppHeading />
      <h2 className="text-lg font-medium">Documents</h2>
      <p className="text-muted-foreground">
        Upload and answers arrive in a later phase. This page is only available after sign-in.
      </p>
      {email ? <p className="text-sm">Signed in as {email}</p> : null}
      {error ? (
        <p role="alert" className="text-sm text-destructive">
          {error}
        </p>
      ) : null}
      <Button type="button" variant="outline" onClick={logout} disabled={pending}>
        {pending ? "Logging out..." : "Log out"}
      </Button>
    </main>
  );
}
