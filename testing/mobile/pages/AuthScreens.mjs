import { BaseMobilePage } from './BaseMobilePage.mjs';

export class AuthScreens extends BaseMobilePage {
  async skipOnboardingIfPresent() {
    const skipBtn = await this.byTextContains('Skip');
    if (await skipBtn.isExisting()) {
      await skipBtn.click();
    }
  }

  async goToSignUp() {
    await this.tapText('Sign Up');
  }

  async fillLogin(email, password) {
    const fields = await this.driver.$$('android.widget.EditText');
    if (fields.length < 2) throw new Error('Expected email and password inputs on LoginActivity');
    await fields[0].setValue(email);
    await fields[1].setValue(password);
    await this.tapText('Sign In');
  }

  async registerUser(name, email, password) {
    const fields = await this.driver.$$('android.widget.EditText');
    if (fields.length < 4) throw new Error('Expected 4 inputs on SignUpActivity');
    await fields[0].setValue(name);
    await fields[1].setValue(email);
    await fields[2].setValue(password);
    await fields[3].setValue(password);
    await this.tapText('Create Account');
  }
}
