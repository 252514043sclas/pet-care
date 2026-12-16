import { BaseMobilePage } from './BaseMobilePage.mjs';

export class DashboardHomeScreen extends BaseMobilePage {
  // Bottom bar has 5 icon-only items with content descriptions: Home, AI Pet Care, Diet, Care, Profile
  async navigateBottomTab(label) {
    await this.tapContentDesc(label);
  }

  async openWeightTracker() {
    await this.tapText('Weight');
  }

  async openVaccinations() {
    await this.tapText('Vaccinations');
  }

  async openHealthScore() {
    await this.tapText('Health Score');
  }
}

export class VaccinationMobileScreen extends BaseMobilePage {
  async tapScheduleReminder() {
    await this.tapText('Schedule Reminder');
  }

  async tapSaveReminder() {
    await this.tapText('Save Reminder');
  }

  async tapCancelReminder() {
    await this.tapText('Cancel Reminder');
  }
}

export class WeightTrackerMobileScreen extends BaseMobilePage {
  async tapAddWeight() {
    await this.tapText('Log Weight');
  }
}

export class AIChatMobileScreen extends BaseMobilePage {
  async sendMessage(prompt) {
    const input = await this.driver.$('android.widget.EditText');
    await input.waitForDisplayed({ timeout: 8000 });
    await input.setValue(prompt);
    await this.tapContentDesc('Send');
  }
}

export class SettingsMobileScreen extends BaseMobilePage {
  async toggleDarkTheme() {
    await this.tapText('Dark');
  }

  async tapLogout() {
    await this.tapText('Logout');
    const confirm = await this.byText('Logout');
    if (await confirm.isExisting()) await confirm.click();
  }
}
