import { AppHeading } from "@/components/app-heading";
import { apiBaseUrl } from "@/lib/api-base";

export default function Home() {
  return (
    <main className="mx-auto flex w-full max-w-2xl flex-1 flex-col justify-center gap-4 px-6 py-16">
      <AppHeading />
      <p className="text-muted-foreground">
        Sign-in, document upload, and cited answers are not in this scaffold
        yet. The browser will call the API at {apiBaseUrl}.
      </p>
    </main>
  );
}
