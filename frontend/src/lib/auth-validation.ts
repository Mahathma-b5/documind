const emailPattern = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

export function authFieldError(email: string, password: string): string | null {
  if (!emailPattern.test(email.trim())) {
    return "Enter a valid email.";
  }
  if (password.length < 8) {
    return "Password must be at least 8 characters.";
  }
  return null;
}
