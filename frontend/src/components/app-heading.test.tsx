import "@testing-library/jest-dom/vitest";
import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";

import { AppHeading } from "./app-heading";

describe("AppHeading", () => {
  it("shows the product name", () => {
    render(<AppHeading />);
    expect(
      screen.getByRole("heading", { name: "DocuMind" }),
    ).toBeInTheDocument();
  });
});
