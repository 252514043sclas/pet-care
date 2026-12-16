export class AuthPages {
  constructor(page) {
    this.page = page;
  }

  async openWelcome() {
    await this.page.goto('/welcome');
  }

  async openLogin() {
    await this.page.goto('/login');
  }

  async openSignUp() {
    await this.page.goto('/signup');
  }

  async signUp({ name, email, password }) {
    await this.page.goto('/signup');
    await this.page.locator('input[name="name"]').fill(name);
    await this.page.locator('input[name="email"]').fill(email);
    await this.page.locator('input[name="password"]').fill(password);
    await this.page.locator('input[name="confirmPassword"]').fill(password);
    await this.page.locator('button[type="submit"]').click();
    await this.page.waitForURL((url) => !url.pathname.includes('/signup'));
  }

  async login({ email, password }) {
    await this.page.goto('/login');
    await this.page.locator('input[name="email"]').fill(email);
    await this.page.locator('input[name="password"]').fill(password);
    await this.page.locator('button[type="submit"]').click();
    await this.page.waitForURL((url) => !url.pathname.includes('/login'));
  }

  async logout() {
    const signOutBtn = this.page.getByRole('button', { name: /sign out|logout/i }).first();
    await signOutBtn.click();
    await this.page.waitForURL(/\/(login|welcome)/);
  }
}
