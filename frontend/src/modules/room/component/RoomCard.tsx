import { useState } from "react";
import type { Room } from "../model/room.types";

interface RoomCardProps {
  room: Room;
  onView: (roomId: number) => void;
}

function RoomCard({ room, onView }: RoomCardProps) {
  const [activeImageIndex, setActiveImageIndex] = useState(0);
  const [previousImageIndex, setPreviousImageIndex] = useState(0);
  const [slideDirection, setSlideDirection] = useState<"left" | "right">("right");
  const [hasChangedImage, setHasChangedImage] = useState(false);
  const imageCount = room.images.length;
  const currentImageIndex = imageCount > 0 ? activeImageIndex % imageCount : 0;
  const imageAnimationClass = hasChangedImage
    ? slideDirection === "right"
      ? "animate-[room-image-slide-from-right_200ms_ease-out]"
      : "animate-[room-image-slide-from-left_200ms_ease-out]"
    : "";

  function changeImage(direction: -1 | 1) {
    setPreviousImageIndex(currentImageIndex);
    setSlideDirection(direction > 0 ? "right" : "left");
    setHasChangedImage(true);
    setActiveImageIndex((index) => (index + direction + imageCount) % imageCount);
  }

  return (
    <article className="overflow-hidden rounded-xl border border-[#deddd7] bg-white shadow-sm transition hover:-translate-y-1 hover:shadow-md">
      {/* Room image */}
      <div className="relative h-48 overflow-hidden bg-[#e8e6df]">
        {room.images.length > 0 ? (
          <>
            {hasChangedImage && imageCount > 1 && (
              <img
                src={room.images[previousImageIndex % imageCount]}
                alt=""
                aria-hidden="true"
                className="absolute inset-0 h-full w-full object-cover"
              />
            )}
            <img
              key={currentImageIndex}
              src={room.images[currentImageIndex]}
              alt={`${room.name} photo ${currentImageIndex + 1}`}
              className={`relative h-full w-full object-cover motion-reduce:animate-none ${imageAnimationClass}`}
            />
          </>
        ) : (
          <div className="flex h-full items-center justify-center text-sm text-[#77766f]">
            No room image available
          </div>
        )}

        {imageCount > 1 && (
          <>
            <button
              type="button"
              aria-label={`Previous image for ${room.name}`}
              onClick={(event) => {
                event.stopPropagation();
                changeImage(-1);
              }}
              className="absolute left-3 top-1/2 flex h-9 w-9 -translate-y-1/2 items-center justify-center rounded-full bg-white/90 p-0 text-[#20262e] shadow transition hover:bg-white"
            >
              <svg aria-hidden="true" viewBox="0 0 16 16" className="block h-5 w-5">
                <path
                  d="m9.5 3-5 5 5 5"
                  fill="none"
                  stroke="currentColor"
                  strokeLinecap="round"
                  strokeLinejoin="round"
                  strokeWidth="2"
                />
              </svg>
            </button>
            <button
              type="button"
              aria-label={`Next image for ${room.name}`}
              onClick={(event) => {
                event.stopPropagation();
                changeImage(1);
              }}
              className="absolute right-3 top-1/2 flex h-9 w-9 -translate-y-1/2 items-center justify-center rounded-full bg-white/90 p-0 text-[#20262e] shadow transition hover:bg-white"
            >
              <svg aria-hidden="true" viewBox="0 0 16 16" className="block h-5 w-5">
                <path
                  d="m6.5 3 5 5-5 5"
                  fill="none"
                  stroke="currentColor"
                  strokeLinecap="round"
                  strokeLinejoin="round"
                  strokeWidth="2"
                />
              </svg>
            </button>
            <span className="absolute bottom-3 left-1/2 -translate-x-1/2 rounded-full bg-black/55 px-2.5 py-1 text-xs text-white">
              {currentImageIndex + 1} / {imageCount}
            </span>
          </>
        )}

        <span className="absolute right-3 top-3 rounded-full bg-white px-3 py-1 text-xs font-medium text-[#32558b] shadow-sm">
          {room.available} available
        </span>
      </div>

      {/* Room information */}
      <div className="space-y-4 p-5">
        <div>
          <p className="text-xs font-medium text-[#77501e]">
            {room.providerName} · {room.location}
          </p>

          <h3 className="mt-2 text-lg font-bold text-[#20262e]">
            {room.name}
          </h3>

          <p className="mt-1 text-sm text-[#737780]">
            {room.type}
          </p>
        </div>

        {/* Price and details */}
        <div className="flex items-center justify-between border-t border-[#e8e7e1] pt-4">
          <div>
            <p className="text-xl font-bold text-[#20262e]">
              ${room.price.toFixed(2)}
            </p>

            <p className="text-xs text-[#737780]">
              Per night
            </p>
          </div>

          <button
            type="button"
            onClick={() => onView(room.id)}
            className="rounded-lg bg-[#32558b] px-4 py-2 text-sm font-medium text-white transition hover:bg-[#274570]"
          >
            Details
          </button>
        </div>
      </div>
    </article>
  );
}

export default RoomCard;