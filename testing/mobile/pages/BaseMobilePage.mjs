export class BaseMobilePage {
  constructor(driver) {
    this.driver = driver;
  }

  async byText(text) {
    return this.driver.$(`android=new UiSelector().text("${text}")`);
  }

  async byTextContains(fragment) {
    return this.driver.$(`android=new UiSelector().textContains("${fragment}")`);
  }

  async byContentDesc(desc) {
    return this.driver.$(`~${desc}`);
  }

  async tapText(text, timeout = 10000) {
    const el = await this.byTextContains(text);
    await el.waitForDisplayed({ timeout });
    await el.click();
  }

  async tapContentDesc(desc, timeout = 10000) {
    const el = await this.byContentDesc(desc);
    await el.waitForDisplayed({ timeout });
    await el.click();
  }

  async currentActivity() {
    return this.driver.getCurrentActivity();
  }

  async captureScreenshot(filePath) {
    await this.driver.saveScreenshot(filePath);
  }
}
