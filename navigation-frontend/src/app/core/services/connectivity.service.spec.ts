import { TestBed } from '@angular/core/testing';
import { ConnectivityService } from './connectivity.service';

describe('ConnectivityService', () => {
  let service: ConnectivityService;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [ConnectivityService] });
    service = TestBed.inject(ConnectivityService);
  });

  it('seeds from navigator.onLine', () => {
    expect(service.online()).toBe(navigator.onLine);
    expect(service.offline()).toBe(!navigator.onLine);
  });

  it('flips to offline on the window "offline" event and back on "online"', () => {
    window.dispatchEvent(new Event('offline'));
    expect(service.online()).toBeFalse();
    expect(service.offline()).toBeTrue();

    window.dispatchEvent(new Event('online'));
    expect(service.online()).toBeTrue();
    expect(service.offline()).toBeFalse();
  });
});
