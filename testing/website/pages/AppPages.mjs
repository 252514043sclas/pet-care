export class AppPages {
  constructor(page) {
    this.page = page;
  }

  async gotoRoute(route) {
    await this.page.goto(route);
    await this.page.waitForLoadState('networkidle');
  }

  async createPet({ name, species = 'Dog', breed = 'Beagle', age = '2', weight = '10.5' }) {
    await this.page.goto('/pets/new');
    const nameInput = this.page.locator('input').first();
    await nameInput.waitFor({ state: 'visible' });
    // Match labels via text/placeholder
    await this.page.getByLabel(/pet name/i).fill(name);
    const speciesSelect = this.page.getByLabel(/species/i);
    if (await speciesSelect.count()) {
      await speciesSelect.selectOption(species);
    }
    await this.page.getByLabel(/breed/i).fill(breed);
    await this.page.getByLabel(/age/i).fill(age);
    await this.page.getByLabel(/weight/i).fill(weight);
    await this.page.getByRole('button', { name: /save|create|add pet/i }).click();
    await this.page.waitForURL((url) => !url.pathname.includes('/pets/new'));
  }
}
